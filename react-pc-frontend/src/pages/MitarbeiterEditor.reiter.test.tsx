import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

// Charakterisierung der Seite vor dem Aufteilen: Übersicht, Reiter, Notizen,
// Dokumente, Lohnabrechnungen, Löschen und Anlegen verhalten sich danach gleich.

vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => false }));

const MAX = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: 'Musterstraße 1', plz: '12345', ort: 'Musterstadt',
    email: 'max@example.invalid', telefon: null, festnetz: null, qualifikation: 'Meister', stundenlohn: 25,
    geburtstag: null, eintrittsdatum: '2020-01-01', aktiv: true, fuehrtZeitkonto: false, abteilungIds: [1],
    abteilungNames: 'Werkstatt', hatAnmeldeCode: false, jahresUrlaub: 30,
};
const DOKUMENTE = [
    { id: 7, originalDateiname: 'Vertrag_Max.pdf', dateityp: 'application/pdf', dateigroesse: 20480, uploadDatum: '2026-03-02T10:00:00', dokumentGruppe: 'DIVERSE_DOKUMENTE', url: '/api/dateien/7' },
];
const NOTIZEN = [{ id: 9, inhalt: 'Schlüssel für Halle 2 bekommen', erstelltAm: '2026-03-05T08:30:00', mitarbeiterId: 4 }];
const ABRECHNUNG = (id: number, jahr: number, monat: number, brutto: number | null, netto: number | null) => ({
    id, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null, jahr, monat,
    originalDateiname: `Lohn_${jahr}_${monat}.pdf`, downloadUrl: `/api/lohnabrechnungen/${id}/download`, bruttolohn: brutto,
    nettolohn: netto, importDatum: '2026-04-01', status: 'IMPORTIERT', hatPdf: true,
});

type Antwort = { ok: boolean; status?: number; json?: () => Promise<unknown>; text?: () => Promise<string> };
const json = (body: unknown, ok = true): Promise<Antwort> => Promise.resolve({ ok, status: ok ? 200 : 500, json: () => Promise.resolve(body) });

const anfragen: { url: string; init?: RequestInit }[] = [];
let lohnAntwort: () => Promise<Antwort>;
let uploadOk: boolean;

beforeEach(() => {
    anfragen.length = 0;
    uploadOk = true;
    lohnAntwort = () => json([ABRECHNUNG(1, 2026, 3, 3000, 2000), ABRECHNUNG(2, 2025, 12, null, null)]);
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        anfragen.push({ url, init });
        const methode = init?.method ?? 'GET';
        if (url.startsWith('/api/mitarbeiter/seite?')) return json({ eintraege: [MAX], gesamt: 1, seite: 0, seitenGroesse: 24 });
        if (url === '/api/mitarbeiter' && methode === 'POST') return json({ ...MAX, ...JSON.parse(String(init!.body)), id: 5 });
        if (url === '/api/abteilungen') return json([{ id: 1, name: 'Werkstatt' }]);
        if (url === '/api/mitarbeiter/4/dokumente' && methode === 'POST') return json({}, uploadOk);
        if (url === '/api/mitarbeiter/4/dokumente') return json(DOKUMENTE);
        if (url === '/api/mitarbeiter/4/notizen') return json(methode === 'POST' ? {} : NOTIZEN);
        if (url === '/api/mitarbeiter/notizen/9') return json({});
        if (url === '/api/mitarbeiter/4' && methode === 'DELETE') return json({});
        if (url === '/api/lohnabrechnungen/berechtigung') return json({ darfLohnSehen: true });
        if (url === '/api/lohnabrechnungen/mitarbeiter/4') return lohnAntwort();
        return json([]);
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const zeichne = () => render(<MemoryRouter><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>);
const oeffneMax = async () => {
    zeichne();
    await userEvent.click(await screen.findByText('Mustermann', { exact: true }));
};

describe('MitarbeiterEditor – Übersicht und Seitenspalte', () => {
    it('zeigt die Karte mit Abteilung und Urlaub und öffnet die Detailansicht mit allen Angaben', async () => {
        zeichne();
        expect(await screen.findByText('Mustermann', { exact: true })).toBeVisible();
        expect(screen.getByText('30 Tage Urlaub')).toBeVisible();
        expect(screen.getByRole('heading', { level: 1, name: 'MITARBEITER' })).toBeVisible();
        await userEvent.click(screen.getByText('Mustermann', { exact: true }));
        expect(await screen.findByRole('heading', { level: 1, name: 'Mustermann, Max' })).toBeVisible();
        expect(screen.getByText('Max Mustermann')).toBeVisible();
        expect(screen.getByText('max@example.invalid')).toBeVisible();
        expect(screen.getByText('Meister')).toBeVisible();
        expect(screen.getByText('30 Tage')).toBeVisible();
        expect(screen.getByText('Konditionen')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: /Zurück/ }));
        expect(await screen.findByRole('heading', { level: 1, name: 'MITARBEITER' })).toBeVisible();
    });

    it('löscht den Mitarbeiter erst nach Rückfrage und kehrt zur Übersicht zurück', async () => {
        await oeffneMax();
        await userEvent.click(screen.getByRole('button', { name: /Mitarbeiter löschen/ }));
        const rueckfrage = await screen.findByRole('dialog', { name: 'Mitarbeiter löschen' });
        await userEvent.click(within(rueckfrage).getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(anfragen.some(a => a.url === '/api/mitarbeiter/4' && a.init?.method === 'DELETE')).toBe(true));
        expect(await screen.findByRole('heading', { level: 1, name: 'MITARBEITER' })).toBeVisible();
    });

    it('legt einen neuen Mitarbeiter an und springt in seine Detailansicht', async () => {
        zeichne();
        await screen.findByText('Mustermann', { exact: true });
        await userEvent.click(screen.getByRole('button', { name: 'Neuer Mitarbeiter' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Neuer Mitarbeiter')).toBeVisible();
        await userEvent.type(within(dialog).getByLabelText('Vorname'), 'Erika');
        await userEvent.type(within(dialog).getByLabelText('Nachname'), 'Musterfrau');
        await userEvent.type(within(dialog).getByLabelText('Jahresurlaub (Tage)'), '28');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(anfragen.some(a => a.url === '/api/mitarbeiter' && a.init?.method === 'POST')).toBe(true));
        const body = JSON.parse(String(anfragen.find(a => a.init?.method === 'POST')!.init!.body));
        expect(body).toMatchObject({ vorname: 'Erika', nachname: 'Musterfrau', jahresUrlaub: 28 });
        expect(await screen.findByText('Mitarbeiter gespeichert. Die Arbeitszeit kannst du jetzt bewusst einrichten.')).toBeVisible();
        expect(screen.getByRole('heading', { level: 1, name: 'Musterfrau, Erika' })).toBeVisible();
    });
});

describe('MitarbeiterEditor – Reiter Dokumente und Notizen', () => {
    it('zeigt die Dokumente, öffnet die PDF-Vorschau und lädt nach dem Hochladen neu', async () => {
        await oeffneMax();
        expect(await screen.findByText('Vertrag_Max.pdf')).toBeVisible();
        expect(screen.getByText(/02\.03\.2026 • 20 KB/)).toBeVisible();
        await userEvent.click(screen.getByTitle('Vorschau'));
        const vorschau = await screen.findByRole('dialog', { name: 'Vertrag_Max.pdf' });
        await userEvent.click(within(vorschau).getByRole('button', { name: 'Vorschau schließen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Vertrag_Max.pdf' })).toBeNull());

        const vorher = anfragen.filter(a => a.url === '/api/mitarbeiter/4/dokumente' && !a.init?.method).length;
        const eingabe = document.getElementById('file-upload') as HTMLInputElement;
        await userEvent.upload(eingabe, new File(['x'], 'Zeugnis.pdf', { type: 'application/pdf' }));
        await waitFor(() => expect(anfragen.some(a => a.url === '/api/mitarbeiter/4/dokumente' && a.init?.method === 'POST')).toBe(true));
        const daten = anfragen.find(a => a.init?.method === 'POST')!.init!.body as FormData;
        expect(daten.get('gruppe')).toBe('DIVERSE_DOKUMENTE');
        await waitFor(() => expect(anfragen.filter(a => a.url === '/api/mitarbeiter/4/dokumente' && !a.init?.method).length).toBe(vorher + 1));
    });

    it('meldet ein fehlgeschlagenes Hochladen als Toast', async () => {
        uploadOk = false;
        await oeffneMax();
        await screen.findByText('Vertrag_Max.pdf');
        await userEvent.upload(document.getElementById('file-upload') as HTMLInputElement, new File(['x'], 'a.pdf'));
        expect(await screen.findByText('Dokument konnte nicht hochgeladen werden.')).toBeVisible();
    });

    it('legt eine Notiz als reinen Text an und löscht sie nach Rückfrage', async () => {
        await oeffneMax();
        await userEvent.click(screen.getByRole('button', { name: /Notizen/ }));
        expect(await screen.findByText('Schlüssel für Halle 2 bekommen')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: /Neue Notiz/ }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByRole('heading', { name: 'Neue Notiz' })).toBeVisible();
        await userEvent.type(within(dialog).getByPlaceholderText('Notiz eingeben...'), '  Neue Arbeitsschuhe  ');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        const post = anfragen.find(a => a.url === '/api/mitarbeiter/4/notizen' && a.init?.method === 'POST')!;
        expect(post.init!.body).toBe('Neue Arbeitsschuhe');

        const loeschen = screen.getByText('Schlüssel für Halle 2 bekommen').parentElement!.querySelector('button')!;
        await userEvent.click(loeschen);
        const rueckfrage = await screen.findByRole('dialog', { name: 'Notiz löschen' });
        await userEvent.click(within(rueckfrage).getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(anfragen.some(a => a.url === '/api/mitarbeiter/notizen/9' && a.init?.method === 'DELETE')).toBe(true));
    });
});

describe('MitarbeiterEditor – Reiter Lohnabrechnungen', () => {
    it('zeigt erst die Ladeanzeige, dann die Abrechnungen nach Jahr und filtert nach Monat', async () => {
        let aufloesen: (a: Antwort) => void = () => {};
        lohnAntwort = () => new Promise(resolve => { aufloesen = resolve; });
        await oeffneMax();
        await userEvent.click(await screen.findByRole('button', { name: /Lohnabrechnungen/ }));
        expect(screen.getByText('Lade Lohnabrechnungen...')).toBeVisible();
        aufloesen({ ok: true, json: () => Promise.resolve([ABRECHNUNG(1, 2026, 3, 3000, 2000), ABRECHNUNG(2, 2025, 12, null, null)]) });
        expect(await screen.findByText('März 2026')).toBeVisible();
        expect(screen.getByText(/Brutto: 3\.000,00\s€/)).toBeVisible();
        expect(screen.getByText(/Netto: 2\.000,00\s€/)).toBeVisible();
        expect(screen.getByText('Lohn_2025_12.pdf')).toBeVisible();
        expect(screen.getByRole('heading', { level: 4, name: '2026' })).toBeVisible();
        expect(screen.getByRole('heading', { level: 4, name: '2025' })).toBeVisible();
        expect(screen.getAllByTitle('PDF herunterladen').map(a => a.getAttribute('href')))
            .toEqual(['/api/lohnabrechnungen/1/download', '/api/lohnabrechnungen/2/download']);

        const [monat] = screen.getAllByRole('combobox');
        expect(monat).toHaveTextContent('Alle Monate');
        await userEvent.click(monat);
        await userEvent.click(await screen.findByRole('option', { name: 'Dezember' }));
        await waitFor(() => expect(screen.queryByText('März 2026')).toBeNull());
        expect(screen.getByText('Dezember 2025')).toBeVisible();
    });

    it('öffnet die PDF-Vorschau mit Monat und Jahr im Titel', async () => {
        await oeffneMax();
        await userEvent.click(await screen.findByRole('button', { name: /Lohnabrechnungen/ }));
        await screen.findByText('März 2026');
        await userEvent.click(screen.getAllByTitle('PDF ansehen')[0]);
        expect(await screen.findByRole('dialog', { name: 'Lohnabrechnung März 2026' })).toBeVisible();
    });

    it('zeigt den Leer-Zustand mit Hinweis auf den automatischen Import', async () => {
        lohnAntwort = () => json([]);
        await oeffneMax();
        await userEvent.click(await screen.findByRole('button', { name: /Lohnabrechnungen/ }));
        expect(await screen.findByText('Keine Lohnabrechnungen vorhanden')).toBeVisible();
        expect(screen.getByText('Lohnabrechnungen kommen automatisch aus den E-Mails des Steuerberaters. Fehlt eine, kannst du sie hier nachtragen.')).toBeVisible();
    });

    it('meldet einen Ladefehler als Toast', async () => {
        lohnAntwort = () => json({}, false);
        await oeffneMax();
        await userEvent.click(await screen.findByRole('button', { name: /Lohnabrechnungen/ }));
        expect(await screen.findByText('Lohnabrechnungen konnten nicht geladen werden.')).toBeVisible();
    });
});
