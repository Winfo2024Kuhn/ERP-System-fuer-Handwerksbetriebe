import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import ZeiterfassungKalender from './ZeiterfassungKalender';

const { toast, anmeldung } = vi.hoisted(() => ({
    anmeldung: { isAdmin: false },
    toast: { error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() },
}));
vi.mock('../components/ui/toast', () => ({ useToast: () => toast }));
vi.mock('../components/ui/confirm-dialog', () => ({ useConfirm: () => async () => true }));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => anmeldung }));

const REGEL = '/api/zeitverwaltung/zeitkorrektur-regel';
const ABGELEHNT = 'Zeiten für andere Tage als heute kann nur ein Admin ändern. Bitte melde dich bei einem Admin.';
const GRUND = /Dieser Tag ist nicht heute/;
const buchung = (id: number) => ({
    id, projektId: 1, projektName: 'Testauftrag', arbeitsgangId: 1, arbeitsgangName: 'Montage',
    startZeit: '07:00', endeZeit: '11:00', dauerMinuten: 240, dauerFormatiert: '4:00', notiz: '', typ: 'ARBEIT',
});
const tag = (nr: number, wochentag: number) => ({
    datum: `2025-08-${String(nr).padStart(2, '0')}`, wochentag, istFeiertag: false, feiertagName: null, sollStunden: 8, istStunden: 4, buchungen: [buchung(nr)],
});

let abgeschlossen: boolean;
let regelAntwort: () => Response | Promise<Response>;
/** Antwort auf Speichern und Löschen einer Buchung. */
let schreibAntwort: () => Response;
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });
const fetchMock = vi.fn(async (input: string, init?: RequestInit) => {
    if (init?.method === 'PUT' || init?.method === 'DELETE') return schreibAntwort();
    if (input === REGEL) return regelAntwort();
    if (input === '/api/mitarbeiter') return json([{ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]);
    if (input.startsWith('/api/zeitverwaltung/kalender')) return json({ tage: [tag(11, 1), tag(12, 2)], sollStundenMonat: 160, istStundenMonat: 8, differenz: 0 });
    if (input === '/api/zeitverwaltung/monatsabschluesse/1/2025/8') return json({ mitarbeiterId: 1, jahr: 2025, monat: 8, festgeschrieben: abgeschlossen, version: 1, sollStunden: 160, gesamtIst: 8, differenz: 0, audit: [] });
    if (input.endsWith('/berechtigung')) return json({ darfMonatAbschliessen: false });
    return json([]);
});

beforeEach(() => {
    vi.clearAllMocks();
    anmeldung.isAdmin = false;
    abgeschlossen = false;
    regelAntwort = () => json({ heute: '2025-08-12', nurHeute: true });
    schreibAntwort = () => json({ message: ABGELEHNT }, 403);
    vi.stubGlobal('fetch', fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

const zeige = (zusatz = '') => render(
    <MemoryRouter initialEntries={[`/zeitbuchungen?mitarbeiterId=1&jahr=2025&monat=8${zusatz}`]}><ZeiterfassungKalender /></MemoryRouter>,
);
const zelle = async (nr: number) => (await screen.findByText(String(nr), { selector: 'span' })).closest('.min-h-32')!;
const regelAbrufe = () => fetchMock.mock.calls.filter(([url]) => url === REGEL).length;

describe('Zeitkalender: ohne Admin-Recht nur heute ändern', () => {
    it('öffnet gestern nur zum Ansehen, heute zum Bearbeiten – „heute“ kommt vom Server', async () => {
        zeige();
        expect(await screen.findByText(/Ändern kannst du nur Zeiten von heute\./)).toBeVisible();
        fireEvent.doubleClick(await zelle(11));
        expect(await screen.findByText(GRUND)).toBeVisible();
        expect(screen.queryByRole('button', { name: /Alle Speichern/ })).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Schließen' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

        fireEvent.doubleClick(await zelle(12));
        expect(await screen.findByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        expect(screen.queryByText(GRUND)).not.toBeInTheDocument();
    });

    it('fragt beim Öffnen eines gesperrten Tages nach und gibt ihn frei, wenn inzwischen Mitternacht war', async () => {
        zeige();
        await screen.findByText(/Ändern kannst du nur Zeiten von heute\./);
        regelAntwort = () => json({ heute: '2025-08-11', nurHeute: true });
        fireEvent.doubleClick(await zelle(11));
        expect(await screen.findByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        expect(screen.queryByText(GRUND)).not.toBeInTheDocument();
    });

    it('lädt die Regel mit „Neu laden“ mit', async () => {
        zeige();
        await screen.findByText(/Ändern kannst du nur Zeiten von heute\./);
        const vorher = regelAbrufe();
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        await waitFor(() => expect(regelAbrufe()).toBe(vorher + 1));
    });

    it('lässt alle Tage bearbeiten, wenn die Einstellung gelockert ist', async () => {
        regelAntwort = () => json({ heute: '2025-08-12', nurHeute: false });
        zeige();
        fireEvent.doubleClick(await zelle(11));
        expect(await screen.findByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        expect(screen.getByText(/um Zeiten zu bearbeiten/)).toBeVisible();
    });

    it('bleibt bei einem Ladefehler gesperrt und sagt das ehrlich', async () => {
        regelAntwort = () => json({}, 500);
        zeige();
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith(expect.stringMatching(/konnte nicht geprüft werden/)));
        fireEvent.doubleClick(await zelle(12));
        const dialog = await screen.findByRole('dialog', { name: 'Tageserfassung' });
        expect(within(dialog).getByText(/konnte nicht geprüft werden/)).toBeVisible();
        expect(within(dialog).queryByRole('button', { name: /Alle Speichern/ })).not.toBeInTheDocument();

        regelAntwort = () => json({ heute: '2025-08-12', nurHeute: true });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Neu laden' }));
        expect(await within(dialog).findByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
    });

    it('öffnet den Tag aus der Glocke erst, wenn die Regel da ist', async () => {
        let liefere!: (antwort: Response) => void;
        regelAntwort = () => new Promise<Response>(fertig => { liefere = fertig; });
        zeige('&tag=2025-08-11');
        await zelle(11);
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/arbeitsgaenge'));
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        await act(async () => liefere(json({ heute: '2025-08-12', nurHeute: true })));
        expect(await screen.findByText(GRUND)).toBeVisible();
    });

    it('prüft beim Öffnen aus der Glocke wie beim Doppelklick nach, wenn der Tag gesperrt ist', async () => {
        let abrufe = 0;
        regelAntwort = () => json({ heute: ++abrufe === 1 ? '2025-08-12' : '2025-08-11', nurHeute: true });
        zeige('&tag=2025-08-11');
        expect(await screen.findByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        expect(abrufe).toBe(2);
    });

    describe('Tag blieb über Mitternacht offen', () => {
        const oeffneHeute = async (admin = false) => {
            anmeldung.isAdmin = admin;
            zeige();
            if (!admin) await screen.findByText(/Ändern kannst du nur Zeiten von heute\./);
            fireEvent.doubleClick(await zelle(12));
            await screen.findByRole('button', { name: /Alle Speichern/ });
            regelAntwort = () => json({ heute: '2025-08-13', nurHeute: true });
        };
        const aendereUndSpeichere = () => {
            fireEvent.change(screen.getByRole('textbox', { name: 'Bis Buchung 1' }), { target: { value: '12:00' } });
            fireEvent.click(screen.getByRole('button', { name: /Alle Speichern/ }));
        };

        it('sperrt nach abgelehntem Speichern mit Grund, die Eingabe bleibt stehen', async () => {
            await oeffneHeute();
            aendereUndSpeichere();
            expect(await screen.findByText(GRUND)).toBeVisible();
            expect(toast.error).toHaveBeenCalledWith(ABGELEHNT);
            expect(screen.getByRole('textbox', { name: 'Bis Buchung 1' })).toHaveValue('12:00');
            expect(screen.getByRole('textbox', { name: 'Bis Buchung 1' })).toBeDisabled();
        });

        it('sperrt nach abgelehntem Löschen, die Buchung bleibt stehen', async () => {
            await oeffneHeute();
            fireEvent.click(screen.getByRole('button', { name: 'Buchung 07:00–11:00 löschen' }));
            expect(await screen.findByText(GRUND)).toBeVisible();
            expect(toast.error).toHaveBeenCalledWith(ABGELEHNT);
            expect(screen.getByRole('textbox', { name: 'Von Buchung 1' })).toBeVisible();
        });

        it('fragt nach anderen Fehlern nicht nach und lässt den Tag offen', async () => {
            await oeffneHeute();
            const vorher = regelAbrufe();
            schreibAntwort = () => json({ message: 'Zeiten überschneiden sich.' }, 409);
            aendereUndSpeichere();
            await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Zeiten überschneiden sich.'));
            expect(regelAbrufe()).toBe(vorher);
            expect(screen.getByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        });

        it('fragt für Admins auch nach einem 403 keine Regel ab', async () => {
            await oeffneHeute(true);
            aendereUndSpeichere();
            await waitFor(() => expect(toast.error).toHaveBeenCalledWith(ABGELEHNT));
            expect(regelAbrufe()).toBe(0);
            expect(screen.getByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        });
    });

    it('nennt im abgeschlossenen Monat weiter den Monat als Grund', async () => {
        abgeschlossen = true;
        zeige();
        await screen.findByText(/Abgeschlossen – die Monatssummen/);
        fireEvent.doubleClick(await zelle(11));
        fireEvent.click(await screen.findByRole('button', { name: 'Nur ansehen' }));
        expect(await screen.findByText(/Dieser Monat ist abgeschlossen/)).toBeVisible();
        expect(screen.queryByText(GRUND)).not.toBeInTheDocument();
    });

    it('zeigt Korrekturen nur zum Ansehen, im Kopf und im Rechtsklick-Menü', async () => {
        zeige();
        expect(await screen.findByRole('button', { name: 'Korrekturen ansehen' })).toBeEnabled();
        fireEvent.contextMenu(await zelle(11));
        fireEvent.click(screen.getAllByRole('button', { name: 'Korrekturen ansehen' })[1]);
        expect(await screen.findByRole('dialog', { name: 'Korrekturen ansehen' })).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Neue Korrektur' })).not.toBeInTheDocument();
    });

    it('fragt für Admins keine Regel ab und lässt jeden Tag bearbeiten', async () => {
        anmeldung.isAdmin = true;
        zeige();
        fireEvent.doubleClick(await zelle(11));
        expect(await screen.findByRole('button', { name: /Alle Speichern/ })).toBeEnabled();
        expect(regelAbrufe()).toBe(0);
    });
});
