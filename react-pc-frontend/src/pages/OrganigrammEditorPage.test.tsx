import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import { testInhalt, testKarte } from '../features/organigramm/testDaten';
import type { Organigramm } from '../features/organigramm/typen';
import OrganigrammEditorPage from './OrganigrammEditorPage';

const rolle = vi.hoisted(() => ({ isAdmin: true }));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: rolle.isAdmin, user: null }) }));

const KEINE = { neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [], entfallen: 0 };
const LEER: Organigramm = {
    vorhanden: false, version: 0, geaendertAm: null, geaendertVon: null, inhalt: null, aenderungen: KEINE,
    firma: { name: 'Mustermann Metallbau', farbe: '#500010', logoVorhanden: false },
};
const VOLL: Organigramm = { ...LEER, vorhanden: true, version: 3, inhalt: testInhalt({ karten: [testKarte('a', 20, 40, { titel: 'Büro' })] }) };
const BAUSTEINE = {
    mitarbeiter: [{ id: 1, name: 'Max Mustermann', positionId: 1, positionName: 'Meister', abteilungen: [{ id: 1, name: 'Werkstatt' }], geschaeftsfuehrung: false }],
    abteilungen: [{ id: 1, name: 'Werkstatt' }], positionen: [{ id: 1, name: 'Meister' }],
};
const antwort = (daten: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(daten), { status }));
let anfragen: { url: string; method: string; body: { version: number; inhalt: { karten: { art: string; titel: string | null }[] } } | null }[];
let beimSpeichern: () => Promise<Response>;

beforeEach(() => {
    rolle.isAdmin = true;
    anfragen = [];
    vi.stubGlobal('innerWidth', 1440);
    localStorage.clear();
});
afterEach(() => vi.unstubAllGlobals());

async function zeige(organigramm: Organigramm) {
    beimSpeichern = () => antwort({ ...VOLL, version: organigramm.version + 1, inhalt: { ...VOLL.inhalt!, ...anfragen.at(-1)!.body!.inhalt } });
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        anfragen.push({ url, method: init?.method ?? 'GET', body: typeof init?.body === 'string' ? JSON.parse(init.body) : null });
        if (url === '/api/organigramm/bausteine') return antwort(BAUSTEINE);
        if (url === '/api/organigramm' && init?.method === 'PUT') return beimSpeichern();
        if (url === '/api/organigramm') return antwort(organigramm);
        return antwort({ eintraege: [], gesamt: 0 });
    }));
    const router = createMemoryRouter([{ path: '/organigramm-editor', element: <OrganigrammEditorPage /> }, { path: '*', element: <p>Andere Seite</p> }], { initialEntries: ['/organigramm-editor'] });
    render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
    await screen.findByRole('heading', { name: 'Organigramm' });
    return userEvent.setup();
}
const speichern = () => screen.getByRole('button', { name: 'Speichern' });
const put = () => anfragen.filter((a) => a.method === 'PUT');

describe('OrganigrammEditorPage', () => {
    it('fängt mit dem Vorschlag an und speichert ihn mit der Version', async () => {
        const user = await zeige(LEER);
        expect(speichern()).toBeDisabled();
        expect(screen.getByText('Das Blatt ist noch leer')).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Vorschlag erstellen' }));
        expect(screen.queryByText('Das Blatt ist noch leer')).not.toBeInTheDocument();
        expect(screen.getByText('Nicht gespeichert')).toBeVisible();
        await user.click(speichern());
        expect(await screen.findByText('Organigramm gespeichert.')).toBeVisible();
        expect(put()[0].body!.version).toBe(0);
        expect(put()[0].body!.inhalt.karten.map((k) => k.art).sort()).toEqual(['ABTEILUNG', 'FREI', 'MITARBEITER']);
        expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    });

    it('lädt erst die Bausteine, dann das Organigramm', async () => {
        await zeige(VOLL);
        expect(anfragen.slice(0, 2).map((a) => a.url)).toEqual(['/api/organigramm/bausteine', '/api/organigramm']);
    });

    it('setzt einen Baustein mit der Tastatur ein und nimmt ihn mit Strg+Z zurück', async () => {
        const user = await zeige(LEER);
        screen.getByTitle('Max Mustermann einsetzen').focus();
        await user.keyboard('{Enter}');
        expect(within(screen.getByRole('complementary', { name: 'Eigenschaften' })).getByLabelText('Name')).toHaveValue('Max Mustermann');
        await user.keyboard('{Control>}z{/Control}');
        expect(screen.getByText('Das Blatt ist noch leer')).toBeVisible();
        expect(screen.getByText('Alles gespeichert')).toBeVisible();
    });

    const feld = (name: string) => within(screen.getByRole('complementary', { name: 'Eigenschaften' })).getByLabelText(name);

    it('speichert mit Strg+S auch aus einem Eingabefeld, samt dem gerade Getippten', async () => {
        const user = await zeige(VOLL);
        await user.clear(feld('Titel'));
        await user.type(feld('Titel'), 'Unser Betrieb');
        // `false` heißt: Der Speichern-Dialog des Browsers bleibt zu.
        expect(fireEvent.keyDown(feld('Titel'), { key: 's', ctrlKey: true })).toBe(false);
        await waitFor(() => expect(put()).toHaveLength(1));
        expect(put()[0].body!.inhalt).toMatchObject({ titel: 'Unser Betrieb' });
        expect(feld('Titel')).toHaveFocus();
    });

    it('speichert mit Strg+S beim Umbenennen auf der Karte den neuen Namen mit', async () => {
        const user = await zeige(LEER);
        await user.click(screen.getByTitle('Freies Feld einsetzen'));
        const eingabe = await screen.findByLabelText('Name auf der Karte');
        await user.clear(eingabe);
        await user.type(eingabe, 'Steuerberater');
        expect(fireEvent.keyDown(eingabe, { key: 's', metaKey: true })).toBe(false);
        await waitFor(() => expect(put()).toHaveLength(1));
        expect(put()[0].body!.inhalt.karten[0].titel).toBe('Steuerberater');
    });

    it('speichert nicht, solange im Feld eine ungültige Zahl steht', async () => {
        const user = await zeige(LEER);
        await user.click(screen.getByTitle('Max Mustermann einsetzen'));
        await user.clear(feld('Breite in Millimetern'));
        await user.type(feld('Breite in Millimetern'), '9999');
        fireEvent.keyDown(feld('Breite in Millimetern'), { key: 's', ctrlKey: true });
        expect(await screen.findByText(/Breite in mm/)).toBeVisible();
        expect(put()).toHaveLength(0);
    });

    it('lässt die übrigen Tasten im Eingabefeld in Ruhe', async () => {
        const user = await zeige(LEER);
        await user.click(screen.getByTitle('Max Mustermann einsetzen'));
        for (const key of ['z', 'd', 'a', 'v']) expect(fireEvent.keyDown(feld('Name'), { key, ctrlKey: true })).toBe(true);
        fireEvent.keyDown(feld('Name'), { key: 'Delete' });
        expect(feld('Name')).toHaveValue('Max Mustermann');
    });

    it('fragt bei 409, statt die Eingaben still zu verwerfen', async () => {
        const user = await zeige(VOLL);
        beimSpeichern = () => antwort({ message: 'Das Organigramm wurde inzwischen geändert.' }, 409);
        await user.click(screen.getByTitle('Max Mustermann einsetzen'));
        await user.click(speichern());
        const dialog = within(await screen.findByRole('dialog'));
        expect(dialog.getByText(/inzwischen geändert\./)).toBeVisible();
        await user.click(dialog.getByRole('button', { name: 'Weiter bearbeiten' }));
        expect(screen.getByText('Nicht gespeichert')).toBeVisible();
        await user.click(speichern());
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByText('Alles gespeichert')).toBeVisible();
    });

    it('lässt auch ohne eigene Änderung speichern, wenn sich im Betrieb etwas geändert hat', async () => {
        const user = await zeige({ ...VOLL, aenderungen: { ...KEINE, neueMitarbeiter: [{ id: 1, name: 'Max Mustermann' }] } });
        expect(screen.getByText(/1 neuer Mitarbeiter/)).toBeVisible();
        expect(screen.getByText('Neu')).toBeVisible();
        await user.click(speichern());
        await waitFor(() => expect(put()).toHaveLength(1));
        await waitFor(() => expect(screen.queryByText(/1 neuer Mitarbeiter/)).not.toBeInTheDocument());
    });

    it('sagt bei den Ständen, warum gerade keiner festgehalten werden kann', async () => {
        const user = await zeige(LEER);
        await user.click(screen.getByRole('button', { name: 'Stände' }));
        expect(await screen.findByText('Speichere das Organigramm zuerst.')).toBeVisible();
        expect(screen.getByRole('button', { name: 'Festhalten' })).toBeDisabled();
        expect(await screen.findByText('Noch kein Stand festgehalten.')).toBeVisible();
    });

    it('zeigt Nicht-Admins nur die Ansicht und fragt die Bausteine gar nicht erst ab', async () => {
        rolle.isAdmin = false;
        await zeige(VOLL);
        expect(screen.getByRole('button', { name: 'PDF öffnen' })).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Speichern' })).not.toBeInTheDocument();
        expect(anfragen.some((a) => a.url.includes('bausteine'))).toBe(false);
        expect(screen.getByRole('link', { name: 'Zurück' })).toHaveAttribute('href', '/mitarbeiter');
    });

    it('wechselt bei schmalem Fenster zur Ansicht und behält Ungespeichertes', async () => {
        const user = await zeige(LEER);
        await user.click(screen.getByTitle('Max Mustermann einsetzen'));
        vi.stubGlobal('innerWidth', 900);
        act(() => { fireEvent(window, new Event('resize')); });
        expect(screen.getByText(/braucht es ein breiteres Fenster.*bleiben erhalten/)).toBeVisible();
        vi.stubGlobal('innerWidth', 1440);
        act(() => { fireEvent(window, new Event('resize')); });
        expect(screen.getByText('Nicht gespeichert')).toBeVisible();
    });

    it('übernimmt eine offene Eingabe, wenn das Fenster zu schmal wird', async () => {
        const user = await zeige(VOLL);
        await user.clear(feld('Titel'));
        await user.type(feld('Titel'), 'Unser Betrieb');
        vi.stubGlobal('innerWidth', 900);
        act(() => { fireEvent(window, new Event('resize')); });
        vi.stubGlobal('innerWidth', 1440);
        act(() => { fireEvent(window, new Event('resize')); });
        expect(feld('Titel')).toHaveValue('Unser Betrieb');
    });
});
