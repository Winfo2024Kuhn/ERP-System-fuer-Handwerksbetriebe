import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { BereichProbe } from '../testHilfen';
import { KalenderSettingsSection } from './KalenderSettingsSection';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../../ui/toast', () => ({ useToast: () => toast }));

const EINSTELLUNGEN = {
    anfrageFrist: { aktiv: true, vonWerktage: 3, bisWerktage: 4 },
    sichtregeln: [
        { art: 'URLAUB', nurAbteilungen: false, abteilungIds: [] },
        { art: 'KRANKHEIT', nurAbteilungen: true, abteilungIds: [2] },
        { art: 'FORTBILDUNG_ZEITAUSGLEICH', nurAbteilungen: false, abteilungIds: [] },
        { art: 'GEBURTSTAG_MITARBEITER', nurAbteilungen: false, abteilungIds: [] },
        { art: 'GEBURTSTAG_KONTAKTE', nurAbteilungen: false, abteilungIds: [] },
    ],
};
const ABTEILUNGEN = [{ id: 1, name: 'Werkstatt' }, { id: 2, name: 'Büro' }];

const json = (daten: unknown, ok = true, status = 200) => Promise.resolve({ ok, status, json: async () => daten });
let fetchMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
    vi.clearAllMocks();
    fetchMock = vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/kalender/einstellungen' && init?.method === 'PUT') return json(JSON.parse(String(init.body)));
        if (url === '/api/kalender/einstellungen') return json(EINSTELLUNGEN);
        if (url === '/api/abteilungen') return json(ABTEILUNGEN);
        if (url.startsWith('/api/kalender/anfrage-frist/vorschau')) {
            return json({ beispielDatum: url.endsWith('bisWerktage=5') ? '2026-12-21' : '2026-12-18' });
        }
        return json({}, false, 404);
    });
    vi.stubGlobal('fetch', fetchMock);
});

const zeige = (thema?: string) => render(<MemoryRouter><BereichProbe Bereich={KalenderSettingsSection} thema={thema} /></MemoryRouter>);
const putBody = () => {
    const aufruf = fetchMock.mock.calls.find(([url, init]) => url === '/api/kalender/einstellungen' && init?.method === 'PUT');
    return aufruf ? JSON.parse(String(aufruf[1].body)) : null;
};

describe('Einstellungen → Kalender: Website-Anfragen', () => {
    it('zeigt Frist, Beispiel, Platzhalter-Hinweis und beide Info-Knöpfe', async () => {
        zeige();
        expect(await screen.findByText('Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.')).toBeInTheDocument();
        expect(screen.getByRole('switch', { name: 'Rückmelde-Termin automatisch eintragen' })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByLabelText('Frist von (Werktage)')).toHaveValue('3');
        expect(screen.getByLabelText('Frist bis (Werktage)')).toHaveValue('4');
        expect(screen.getByText('{{ANTWORTFRIST}}')).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /Mailtexte für Dokumente öffnen/ })).toHaveAttribute('href', '/email-textvorlagen');
        expect(screen.getByRole('button', { name: 'Mehr zu: Website-Anfragen' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('link', { name: /Wer sieht was/ }));
        expect(screen.getByRole('button', { name: 'Mehr zu: Wer sieht was im Kalender' })).toBeInTheDocument();
    });

    it('prüft „Von“ und „Bis“ vor dem Speichern und sperrt den Knopf mit Grund', async () => {
        zeige();
        const von = await screen.findByLabelText('Frist von (Werktage)');
        fireEvent.change(von, { target: { value: '5' } });
        expect(screen.getByRole('alert')).toHaveTextContent('‚Von‘ darf nicht größer als ‚Bis‘ sein.');
        const knopf = screen.getByRole('button', { name: 'Speichern' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAttribute('title', '‚Von‘ darf nicht größer als ‚Bis‘ sein.');

        fireEvent.change(von, { target: { value: '0' } });
        expect(screen.getByRole('alert')).toHaveTextContent('Die Frist muss zwischen 1 und 30 Werktagen liegen.');
    });

    it('speichert die Frist, behält die Sichtregeln und meldet sich', async () => {
        zeige();
        fireEvent.change(await screen.findByLabelText('Frist bis (Werktage)'), { target: { value: '5' } });
        expect(await screen.findByText('Kommt heute eine Anfrage, steht der Termin am Montag, 21.12.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Frist für Website-Anfragen gespeichert.'));
        expect(putBody()).toEqual({ ...EINSTELLUNGEN, anfrageFrist: { aktiv: true, vonWerktage: 3, bisWerktage: 5 } });
    });

    it('meldet einen Fehler des Servers beim Speichern', async () => {
        zeige();
        await screen.findByText('Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.');
        fireEvent.click(screen.getByRole('switch', { name: 'Rückmelde-Termin automatisch eintragen' }));
        fetchMock.mockImplementationOnce(() => json({ message: 'Die Frist muss zwischen 1 und 30 Werktagen liegen.' }, false, 400));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Die Frist muss zwischen 1 und 30 Werktagen liegen.'));
    });

    it('Kopierknopf legt den Platzhalter in die Zwischenablage', async () => {
        const writeText = vi.fn().mockResolvedValue(undefined);
        Object.assign(navigator, { clipboard: { writeText } });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Platzhalter kopieren' }));
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Platzhalter {{ANTWORTFRIST}} kopiert.'));
        expect(writeText).toHaveBeenCalledWith('{{ANTWORTFRIST}}');
    });

    it('meldet, wenn Kopieren nicht geht', async () => {
        Object.assign(navigator, { clipboard: { writeText: vi.fn().mockRejectedValue(new Error('verboten')) } });
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Platzhalter kopieren' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Kopieren hat nicht geklappt. Bitte {{ANTWORTFRIST}} von Hand eintragen.'));
    });
});

describe('Einstellungen → Kalender: Wer sieht was', () => {
    it('zeigt je Art „Alle | Nur Abteilungen“ und bei „Nur Abteilungen“ die Abteilungen als Chips', async () => {
        zeige('sichtbarkeit');
        const krankheit = await screen.findByRole('group', { name: 'Krankheit' });
        expect(within(krankheit).getByRole('radio', { name: 'Nur Abteilungen' })).toHaveAttribute('aria-checked', 'true');
        expect(within(krankheit).getByRole('button', { name: 'Büro' })).toHaveAttribute('aria-pressed', 'true');
        expect(within(krankheit).getByRole('button', { name: 'Werkstatt' })).toHaveAttribute('aria-pressed', 'false');

        const urlaub = screen.getByRole('group', { name: 'Urlaub' });
        expect(within(urlaub).getByRole('radio', { name: 'Alle' })).toHaveAttribute('aria-checked', 'true');
        expect(within(urlaub).queryByRole('button', { name: 'Büro' })).not.toBeInTheDocument();
    });

    it('speichert gewählte Abteilungen und lässt die Frist unverändert', async () => {
        zeige('sichtbarkeit');
        const urlaub = await screen.findByRole('group', { name: 'Urlaub' });
        fireEvent.click(within(urlaub).getByRole('radio', { name: 'Nur Abteilungen' }));
        fireEvent.click(within(urlaub).getByRole('button', { name: 'Werkstatt' }));
        const krankheit = screen.getByRole('group', { name: 'Krankheit' });
        fireEvent.click(within(krankheit).getByRole('button', { name: 'Werkstatt' }));
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Sichtbarkeit im Kalender gespeichert.'));
        const body = putBody();
        expect(body.anfrageFrist).toEqual(EINSTELLUNGEN.anfrageFrist);
        expect(body.sichtregeln[0]).toEqual({ art: 'URLAUB', nurAbteilungen: true, abteilungIds: [1] });
        expect(body.sichtregeln[1]).toEqual({ art: 'KRANKHEIT', nurAbteilungen: true, abteilungIds: [2, 1] });
    });

    it('warnt, wenn bei „Nur Abteilungen“ keine gewählt ist', async () => {
        zeige('sichtbarkeit');
        const urlaub = await screen.findByRole('group', { name: 'Urlaub' });
        fireEvent.click(within(urlaub).getByRole('radio', { name: 'Nur Abteilungen' }));
        expect(urlaub).toHaveTextContent('Keine Abteilung gewählt');
    });

    it('zeigt einen Ladefehler mit „Neu laden“ und Toast', async () => {
        fetchMock.mockImplementationOnce(() => json({ message: 'Nur für Administratoren.' }, false, 403));
        zeige();
        expect(await screen.findByRole('alert')).toHaveTextContent('Nur für Administratoren.');
        // Den Toast meldet die Karte einen Render nach dem Fehlertext.
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Nur für Administratoren.'));
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByLabelText('Frist von (Werktage)')).toBeInTheDocument();
    });

    it('zeigt den Stand im Verzeichnis und zieht ihn nach dem Speichern nach', async () => {
        zeige('sichtbarkeit');
        const urlaub = await screen.findByRole('group', { name: 'Urlaub' });
        expect(screen.getByRole('link', { name: /Website-Anfragen/ })).toHaveTextContent('Antwort in 3–4 Werktagen');
        const eintrag = screen.getByRole('link', { name: /Wer sieht was/ });
        expect(eintrag).toHaveTextContent('1 von 5 Arten eingeschränkt');
        fireEvent.click(within(urlaub).getByRole('radio', { name: 'Nur Abteilungen' }));
        expect(eintrag).toHaveTextContent('1 von 5 Arten eingeschränkt');
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(eintrag).toHaveTextContent('2 von 5 Arten eingeschränkt'));
    });
});
