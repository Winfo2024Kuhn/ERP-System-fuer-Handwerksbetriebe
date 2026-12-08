import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => false }));

const MINIJOBBERIN = {
    id: 7, vorname: 'Erika', nachname: 'Musterfrau', strasse: null, plz: null, ort: null, email: null, telefon: null, festnetz: null,
    qualifikation: null, stundenlohn: 12, geburtstag: null, eintrittsdatum: '2026-01-01', aktiv: true, fuehrtZeitkonto: false,
    abteilungIds: [], abteilungNames: null, hatAnmeldeCode: false, jahresUrlaub: 20, beschaeftigungsart: 'MINIJOB',
    lohnart: 'MINIJOB_GRENZE', festerMonatslohn: null, keineVerkaufbarenStunden: true, monatslohnAktuell: 603,
};

const antwort = (body: unknown, ok = true) => Promise.resolve({ ok, status: ok ? 200 : 400, json: () => Promise.resolve(body) });
const anfragen: { url: string; init?: RequestInit }[] = [];

beforeEach(() => {
    anfragen.length = 0;
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        anfragen.push({ url, init });
        if (url.startsWith('/api/mitarbeiter/seite?')) return antwort({ eintraege: [MINIJOBBERIN], gesamt: 1, seite: 0, seitenGroesse: 24 });
        if (url === '/api/mitarbeiter/7' && init?.method === 'PUT') return antwort({ ...MINIJOBBERIN, ...JSON.parse(String(init.body)), monatslohnAktuell: 2500 });
        if (url === '/api/lohnabrechnungen/berechtigung') return antwort({ darfLohnSehen: true });
        if (url === '/api/lohn-stammdaten/minijob-grenzen') return antwort([{ id: 1, gueltigAb: '2026-01-01', betragMonat: 603 }]);
        if (url === '/api/zeitverwaltung/zeitkonten/7') return antwort({ mitarbeiterId: 7, fuehrtZeitkonto: false, eingerichtet: false, aktuell: null, letzteVersion: null, historie: [] });
        return antwort([]);
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const zeichne = () => render(<MemoryRouter><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>);

describe('MitarbeiterEditor – Lohnart', () => {
    it('zeigt unter Konditionen den Monatsbetrag der Minijob-Grenze und die Büro-Markierung', async () => {
        zeichne();
        await userEvent.click(await screen.findByText('Musterfrau', { exact: true }));
        expect(await screen.findByText('Lohn: Minijob-Grenze')).toBeVisible();
        expect(screen.getByText(/^603,00\s€ im Monat$/)).toBeVisible();
        expect(screen.getByText('Büro, keine verkaufbaren Stunden')).toBeVisible();
    });

    it('speichert Lohnart, festen Monatslohn und „Keine verkaufbaren Stunden“, ohne den Monatslohn-Lesewert', async () => {
        zeichne();
        await userEvent.click(await screen.findByText('Musterfrau', { exact: true }));
        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        const dialog = await screen.findByRole('dialog');
        await userEvent.click(within(dialog).getByRole('radio', { name: 'Fester Monatslohn' }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Bitte einen festen Monatslohn über 0 € eintragen.')).toBeVisible();
        expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(false);

        await userEvent.type(within(dialog).getByRole('textbox', { name: 'Monatslohn (€)' }), '2500');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(true));
        const body = JSON.parse(String(anfragen.find(a => a.init?.method === 'PUT')!.init!.body));
        expect(body).toMatchObject({ lohnart: 'MONATSLOHN', festerMonatslohn: 2500, keineVerkaufbarenStunden: true });
        expect(body).not.toHaveProperty('monatslohnAktuell');
    });
});
