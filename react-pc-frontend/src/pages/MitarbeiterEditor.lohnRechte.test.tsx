import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

const rolle = vi.hoisted(() => ({ isAdmin: false }));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: rolle.isAdmin, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => false }));

// So liefert der Server Lohnfelder an Nicht-Admins: leer.
const CHEF = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null, email: null, telefon: null, festnetz: null,
    qualifikation: 'Meister', stundenlohn: null, geburtstag: null, eintrittsdatum: '2020-01-01', aktiv: true, fuehrtZeitkonto: false,
    abteilungIds: [], abteilungNames: null, hatAnmeldeCode: false, jahresUrlaub: 30, beschaeftigungsart: 'REGULAER',
    istGeschaeftsfuehrer: true, kalkulatorischerLohnMonat: null, geldwertVorteilMonat: null, produktiveStundenProWoche: null,
    lohnart: null, festerMonatslohn: null, keineVerkaufbarenStunden: null, monatslohnAktuell: null,
};
const LOHN_FELDER = ['stundenlohn', 'festerMonatslohn', 'monatslohnAktuell', 'kalkulatorischerLohnMonat', 'geldwertVorteilMonat',
    'produktiveStundenProWoche', 'lohnart', 'keineVerkaufbarenStunden'];

const antwort = (body: unknown, ok = true) => Promise.resolve({ ok, status: ok ? 200 : 400, json: () => Promise.resolve(body) });
const anfragen: { url: string; init?: RequestInit }[] = [];

beforeEach(() => {
    anfragen.length = 0;
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        anfragen.push({ url, init });
        if (url.startsWith('/api/mitarbeiter/seite?')) return antwort({ eintraege: [CHEF], gesamt: 1, seite: 0, seitenGroesse: 24 });
        // Das Lohnrecht kommt vom Server (Admin oder Geschäftsführer), hier wie die Admin-Rolle.
        if (url === '/api/lohnabrechnungen/berechtigung') return antwort({ darfLohnSehen: rolle.isAdmin });
        if (url.startsWith('/api/mitarbeiter/') && init?.method === 'PUT') return antwort({ ...CHEF, ...JSON.parse(String(init.body)) });
        return antwort([]);
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const zeichne = () => render(<MemoryRouter><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>);

describe('MitarbeiterEditor – Lohndaten und Lohnabrechnungen nur für Admins', () => {
    it('zeigt Nicht-Admins weder Lohn, Stundenlohn-Verlauf, Lohnabrechnungen noch Lohnfelder im Dialog', async () => {
        rolle.isAdmin = false;
        zeichne();
        await userEvent.click(await screen.findByText('Mustermann', { exact: true }));
        expect(screen.getByText('Jahresurlaub')).toBeVisible();
        expect(screen.queryByRole('button', { name: /Stundenlohn-Verlauf/ })).toBeNull();
        expect(screen.queryByRole('button', { name: /Lohnabrechnungen/ })).toBeNull();
        expect(anfragen.filter(a => a.url !== '/api/lohnabrechnungen/berechtigung')
            .some(a => a.url.includes('lohnabrechnungen') || a.url.includes('stundenlohn-historie'))).toBe(false);
        expect(screen.queryByText('Stundenlohn', { exact: true })).toBeNull();
        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).queryByText('Keine verkaufbaren Stunden (z. B. Büro)')).toBeNull();
        expect(within(dialog).queryByRole('textbox', { name: /Produktive Stunden pro Woche/ })).toBeNull();
        expect(within(dialog).queryByLabelText(/Lohn/)).toBeNull();
    });

    it('schickt beim Speichern als Nicht-Admin keine Lohnfelder mit', async () => {
        rolle.isAdmin = false;
        zeichne();
        await userEvent.click(await screen.findByText('Mustermann', { exact: true }));
        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        const dialog = await screen.findByRole('dialog');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(true));
        const body = JSON.parse(String(anfragen.find(a => a.init?.method === 'PUT')!.init!.body));
        for (const feld of LOHN_FELDER) expect(body).not.toHaveProperty(feld);
        expect(body).toMatchObject({ vorname: 'Max', jahresUrlaub: 30, istGeschaeftsfuehrer: true });
    });

    it('zeigt Admins Lohn, Stundenlohn-Verlauf, Lohnabrechnungen und die Lohnfelder', async () => {
        rolle.isAdmin = true;
        zeichne();
        await userEvent.click(await screen.findByText('Mustermann', { exact: true }));
        expect(screen.getByRole('button', { name: /Stundenlohn-Verlauf/ })).toBeVisible();
        await userEvent.click(await screen.findByRole('button', { name: /Lohnabrechnungen/ }));
        await waitFor(() => expect(anfragen.some(a => a.url === '/api/lohnabrechnungen/mitarbeiter/4')).toBe(true));
        expect(screen.getByText('Stundenlohn', { exact: true })).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Keine verkaufbaren Stunden (z. B. Büro)')).toBeVisible();
        expect(within(dialog).getByRole('textbox', { name: /Produktive Stunden pro Woche/ })).toBeVisible();
    });
});
