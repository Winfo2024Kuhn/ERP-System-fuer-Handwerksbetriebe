import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { testInhalt, testKarte } from '../../organigramm/testDaten';
import { OrganigrammReiter } from './OrganigrammReiter';

const KEINE = { neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [], entfallen: 0 };
const FIRMA = { name: 'Mustermann Metallbau', farbe: '#500010', logoVorhanden: false };
const GESPEICHERT = {
    vorhanden: true, version: 3, geaendertAm: '2026-12-28T09:15:00', geaendertVon: 'Max Mustermann', firma: FIRMA, aenderungen: KEINE,
    inhalt: testInhalt({ titel: 'So sind wir aufgestellt', karten: [testKarte('a', 20, 40, { titel: 'Büro' })] }),
};
const antwort = (daten: unknown, status = 200) => Promise.resolve(new Response(status === 204 ? null : JSON.stringify(daten), { status }));

function zeige(thema: 'uebersicht' | 'positionen', fetchMock: ReturnType<typeof vi.fn>) {
    vi.stubGlobal('fetch', fetchMock);
    render(<MemoryRouter><ConfirmProvider><ToastProvider><OrganigrammReiter thema={thema} /></ToastProvider></ConfirmProvider></MemoryRouter>);
    return userEvent.setup();
}

afterEach(() => vi.unstubAllGlobals());

describe('Reiter Organigramm: Übersicht', () => {
    it('zeigt Vorschau, letzten Speicherstand und den Weg in den Editor im neuen Tab', async () => {
        zeige('uebersicht', vi.fn(() => antwort(GESPEICHERT)));
        expect(await screen.findByRole('img', { name: /So sind wir aufgestellt/ })).toBeVisible();
        expect(screen.getByText(/Zuletzt gespeichert am 28\.12\.2026.*von Max Mustermann/)).toBeVisible();
        const knopf = screen.getByRole('link', { name: 'Organigramm bearbeiten' });
        expect(knopf).toHaveAttribute('href', '/organigramm-editor');
        expect(knopf).toHaveAttribute('target', '_blank');
        expect(screen.getByRole('button', { name: 'PDF öffnen' })).toBeEnabled();
    });

    it('bietet ohne gespeichertes Organigramm „Neues Organigramm“ an', async () => {
        zeige('uebersicht', vi.fn(() => antwort({ ...GESPEICHERT, vorhanden: false, inhalt: null, geaendertAm: null, geaendertVon: null })));
        expect(await screen.findByRole('link', { name: 'Neues Organigramm' })).toBeVisible();
        expect(screen.queryByRole('button', { name: 'PDF öffnen' })).not.toBeInTheDocument();
    });

    it('nennt, was sich seit dem Speichern geändert hat', async () => {
        zeige('uebersicht', vi.fn(() => antwort({ ...GESPEICHERT, aenderungen: { ...KEINE, neueMitarbeiter: [{ id: 5, name: 'Erika Musterfrau' }] } })));
        expect(await screen.findByText(/Seit dem letzten Speichern: 1 neuer Mitarbeiter/)).toBeVisible();
    });

    it('lädt neu, wenn man in den Tab zurückkommt', async () => {
        const fetchMock = vi.fn(() => antwort(GESPEICHERT));
        zeige('uebersicht', fetchMock);
        await screen.findByRole('img', { name: /So sind wir/ });
        const vorher = fetchMock.mock.calls.length;
        await act(async () => { document.dispatchEvent(new Event('visibilitychange')); });
        await waitFor(() => expect(fetchMock.mock.calls.length).toBe(vorher + 1));
        expect(screen.getByRole('img', { name: /So sind wir/ })).toBeVisible();
    });
});

describe('Reiter Organigramm: Positionen', () => {
    const LISTE = [{ id: 1, name: 'Monteur', beschreibung: 'Montage auf der Baustelle', anzahlMitarbeiter: 3 }];

    it('legt eine Position an und lädt die Liste neu', async () => {
        const fetchMock = vi.fn((_url: string, init?: RequestInit) => antwort(init?.method === 'POST' ? { id: 2 } : LISTE, init?.method === 'POST' ? 201 : 200));
        const user = zeige('positionen', fetchMock);
        expect(await screen.findByText('Montage auf der Baustelle')).toBeVisible();
        await user.click(screen.getByRole('button', { name: 'Neue Position' }));
        const dialog = within(await screen.findByRole('dialog'));
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Trag einen Namen für die Position ein.')).toBeVisible();
        await user.type(dialog.getByRole('textbox', { name: 'Name *' }), ' Werkstattleiter ');
        await user.click(dialog.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST')!;
        expect(post[0]).toBe('/api/positionen');
        expect(JSON.parse(String(post[1]!.body))).toEqual({ name: 'Werkstattleiter', beschreibung: null });
        expect(fetchMock.mock.calls.filter(([, init]) => !init?.method)).toHaveLength(2);
    });

    it('zeigt beim Löschen die Begründung des Servers', async () => {
        const user = zeige('positionen', vi.fn((_url: string, init?: RequestInit) => (init?.method === 'DELETE' ? antwort({ message: '3 Mitarbeiter haben diese Position.' }, 409) : antwort(LISTE))));
        await user.click(await screen.findByRole('button', { name: 'Position Monteur löschen' }));
        await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }));
        expect(await screen.findByText('3 Mitarbeiter haben diese Position.')).toBeVisible();
        expect(screen.getByText('Monteur')).toBeVisible();
    });
});
