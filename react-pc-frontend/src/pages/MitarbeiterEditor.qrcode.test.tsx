import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => false }));

const ALTER_CODE = '00000000-0000-4000-8000-00000000a1d0';
const NEUER_CODE = '00000000-0000-4000-8000-00000000beef';

const mitarbeiter = (hatAnmeldeCode: boolean) => ({
    id: 42, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null,
    email: 'max.mustermann@example.invalid', telefon: null, festnetz: null, qualifikation: null,
    stundenlohn: null, geburtstag: null, eintrittsdatum: '2026-01-01', aktiv: true,
    fuehrtZeitkonto: false, abteilungIds: [], abteilungNames: null, hatAnmeldeCode, jahresUrlaub: 30,
});

interface Stand { vorhanden: boolean; anzeigbar: boolean; code: string | null }

const json = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status }));

describe('MitarbeiterEditor – QR-Code für die Handy-App', () => {
    const requests: { url: string; init?: RequestInit }[] = [];
    let hatCode: boolean;
    let geladen: Stand | 'fehler';
    let erstellt: Stand;

    beforeEach(() => {
        requests.length = 0;
        hatCode = true;
        geladen = { vorhanden: true, anzeigbar: true, code: ALTER_CODE };
        erstellt = { vorhanden: true, anzeigbar: true, code: NEUER_CODE };
        global.fetch = vi.fn((url: string, init?: RequestInit) => {
            requests.push({ url, init });
            if (url.startsWith('/api/mitarbeiter/seite?')) return json({ eintraege: [mitarbeiter(hatCode)], gesamt: 1, seite: 0, seitenGroesse: 24 });
            if (url === '/api/mitarbeiter/42/anmelde-code' && init?.method === 'POST') { hatCode = true; return json(erstellt); }
            if (url === '/api/mitarbeiter/42/anmelde-code') {
                return geladen === 'fehler' ? json({ message: 'Keine Berechtigung.' }, 403) : json(geladen);
            }
            return json([]);
        }) as unknown as typeof fetch;
    });

    afterEach(() => { vi.restoreAllMocks(); });

    const erstellungen = () => requests.filter(r => r.url === '/api/mitarbeiter/42/anmelde-code' && r.init?.method === 'POST');

    const oeffneDetail = async () => {
        const user = userEvent.setup();
        render(<MemoryRouter><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>);
        await user.click(await screen.findByText('Mustermann', { exact: true }));
        return user;
    };

    const oeffneDialog = async () => {
        const user = await oeffneDetail();
        await user.click(await screen.findByRole('button', { name: 'QR-Code' }));
        const dialog = await screen.findByRole('dialog', { name: 'QR-Code für die Handy-App' });
        return { user, dialog };
    };

    it('lädt den Code erst beim Öffnen und zeigt QR-Code, Code zum Abtippen und Herunterladen', async () => {
        const user = await oeffneDetail();
        expect(requests.some(r => r.url.endsWith('/anmelde-code'))).toBe(false);
        await user.click(await screen.findByRole('button', { name: 'QR-Code' }));
        const dialog = await screen.findByRole('dialog', { name: 'QR-Code für die Handy-App' });

        expect(await within(dialog).findByText(ALTER_CODE)).toBeVisible();
        expect(within(dialog).getByRole('img', { name: 'QR-Code für die Handy-App von Max' })).toHaveAttribute('src', '/api/mitarbeiter/42/qr-code?width=250&height=250');
        expect(within(dialog).getByText('Mit diesem QR-Code meldet sich Max in der Handy-App an. Der Code läuft nicht ab.')).toBeVisible();
        expect(within(dialog).queryByText(/einmalig/)).not.toBeInTheDocument();
        expect(within(dialog).getByRole('button', { name: 'Herunterladen' })).toBeEnabled();
        expect(within(dialog).getByRole('button', { name: 'Mehr zu: Anmelde-Code' })).toBeVisible();
        expect(within(dialog).getByRole('button', { name: 'Mehr zu: Neuen Code erstellen' })).toBeVisible();
    });

    it('zeigt einen sicher gespeicherten Code ohne QR-Code und ohne Herunterladen', async () => {
        geladen = { vorhanden: true, anzeigbar: false, code: null };
        const { dialog } = await oeffneDialog();

        expect(await within(dialog).findByText(/Der Code ist sicher gespeichert und lässt sich hier nicht mehr anzeigen\./)).toBeVisible();
        expect(within(dialog).queryByRole('img')).not.toBeInTheDocument();
        expect(within(dialog).queryByRole('button', { name: 'Herunterladen' })).not.toBeInTheDocument();
        expect(within(dialog).getByRole('button', { name: 'Neuen Code erstellen' })).toBeEnabled();
    });

    it('fragt vor dem Ersetzen nach und zeigt danach den neuen Code', async () => {
        const { user, dialog } = await oeffneDialog();
        await within(dialog).findByText(ALTER_CODE);
        const bildName = 'QR-Code für die Handy-App von Max';
        const alteBildAdresse = within(dialog).getByRole('img', { name: bildName }).getAttribute('src');
        await user.click(within(dialog).getByRole('button', { name: 'Neuen Code erstellen' }));

        const rueckfrage = await screen.findByRole('dialog', { name: 'Neuen Code erstellen?' });
        expect(within(rueckfrage).getByText('Der bisherige Code gilt danach sofort nicht mehr. Jedes Handy, das damit angemeldet ist, wird abgemeldet. Max meldet sich mit dem neuen QR-Code wieder an.')).toBeVisible();
        expect(within(rueckfrage).getByRole('button', { name: 'Abbrechen' })).toHaveFocus();
        await user.click(within(rueckfrage).getByRole('button', { name: 'Abbrechen' }));
        expect(erstellungen()).toHaveLength(0);

        await user.click(within(dialog).getByRole('button', { name: 'Neuen Code erstellen' }));
        const zweite = await screen.findByRole('dialog', { name: 'Neuen Code erstellen?' });
        await user.click(within(zweite).getByRole('button', { name: 'Neuen Code erstellen' }));
        await waitFor(() => expect(erstellungen()).toHaveLength(1));
        expect(await within(dialog).findByText(NEUER_CODE)).toBeVisible();
        expect(await screen.findByText('Neuer Code erstellt. Der alte gilt nicht mehr.')).toBeVisible();
        // Das QR-Bild lädt neu (neue Adresse), ohne dass der Code in die Adresse kommt.
        const neueBildAdresse = within(dialog).getByRole('img', { name: bildName }).getAttribute('src');
        expect(neueBildAdresse).not.toBe(alteBildAdresse);
        expect(neueBildAdresse).toMatch(/^\/api\/mitarbeiter\/42\/qr-code\?/);
        expect(neueBildAdresse).not.toContain(NEUER_CODE);
    });

    it('zeigt einen neuen, nur jetzt sichtbaren Code als Text mit Hinweis zum Notieren', async () => {
        erstellt = { vorhanden: true, anzeigbar: false, code: NEUER_CODE };
        const { user, dialog } = await oeffneDialog();
        await within(dialog).findByText(ALTER_CODE);
        await user.click(within(dialog).getByRole('button', { name: 'Neuen Code erstellen' }));
        const rueckfrage = await screen.findByRole('dialog', { name: 'Neuen Code erstellen?' });
        await user.click(within(rueckfrage).getByRole('button', { name: 'Neuen Code erstellen' }));

        expect(await within(dialog).findByText(NEUER_CODE)).toBeVisible();
        expect(within(dialog).getByText('Bitte jetzt notieren oder gleich am Handy eingeben. Später lässt sich dieser Code nicht mehr anzeigen.')).toBeVisible();
        expect(within(dialog).queryByRole('img')).not.toBeInTheDocument();
        expect(within(dialog).queryByRole('button', { name: 'Herunterladen' })).not.toBeInTheDocument();
    });

    it('erstellt ohne Code über den Kopf-Knopf einen Code, öffnet den Dialog und zeigt danach „QR-Code“', async () => {
        hatCode = false;
        const user = await oeffneDetail();
        expect(screen.queryByRole('button', { name: 'QR-Code' })).not.toBeInTheDocument();
        await user.click(await screen.findByRole('button', { name: 'Code erstellen' }));

        await waitFor(() => expect(erstellungen()).toHaveLength(1));
        const dialog = await screen.findByRole('dialog', { name: 'QR-Code für die Handy-App' });
        expect(await within(dialog).findByText(NEUER_CODE)).toBeVisible();
        expect(screen.getByRole('button', { name: 'QR-Code' })).toBeInTheDocument();
    });

    it('zeigt nach dem Erstellen auch beim erneuten Öffnen aus der Übersicht „QR-Code“ statt „Code erstellen“', async () => {
        // Die Übersicht lädt nach dem Erstellen neu. Sonst käme Max mit dem alten Stand (ohne Code)
        // zurück, und „Code erstellen“ würde den gerade erstellten Code ohne Rückfrage ersetzen.
        hatCode = false;
        const user = await oeffneDetail();
        await user.click(await screen.findByRole('button', { name: 'Code erstellen' }));
        await screen.findByRole('dialog', { name: 'QR-Code für die Handy-App' });
        await user.keyboard('{Escape}');
        await user.click(screen.getByRole('button', { name: 'Zurück' }));
        await waitFor(() => expect(requests.filter(r => r.url.startsWith('/api/mitarbeiter/seite?'))).toHaveLength(2));
        await user.click(await screen.findByText('Mustermann', { exact: true }));

        expect(await screen.findByRole('button', { name: 'QR-Code' })).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Code erstellen' })).not.toBeInTheDocument();
        expect(erstellungen()).toHaveLength(1);
    });

    it('zeigt ohne Code einen Leerzustand mit „Code erstellen“', async () => {
        geladen = { vorhanden: false, anzeigbar: false, code: null };
        const { user, dialog } = await oeffneDialog();
        expect(await within(dialog).findByText('Noch kein Code vorhanden')).toBeVisible();
        await user.click(within(dialog).getByRole('button', { name: 'Code erstellen' }));
        await waitFor(() => expect(erstellungen()).toHaveLength(1));
        expect(await within(dialog).findByText(NEUER_CODE)).toBeVisible();
    });

    it('meldet einen Ladefehler als Toast und bietet „Erneut versuchen“ an', async () => {
        geladen = 'fehler';
        const { user, dialog } = await oeffneDialog();
        expect(await screen.findAllByText('Keine Berechtigung.')).not.toHaveLength(0);
        geladen = { vorhanden: true, anzeigbar: true, code: ALTER_CODE };
        await user.click(within(dialog).getByRole('button', { name: 'Erneut versuchen' }));
        expect(await within(dialog).findByText(ALTER_CODE)).toBeVisible();
    });

    it('kopiert den Code und meldet, wenn der Browser das Kopieren verweigert', async () => {
        const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValueOnce().mockRejectedValueOnce(new Error('verweigert'));
        const { user, dialog } = await oeffneDialog();
        await user.click(await within(dialog).findByRole('button', { name: 'Code kopieren' }));
        expect(writeText).toHaveBeenCalledWith(ALTER_CODE);
        await user.click(within(dialog).getByRole('button', { name: 'Code kopieren' }));
        expect(await screen.findByText('Code konnte nicht kopiert werden. Bitte von Hand markieren und kopieren.')).toBeVisible();
    });
});
