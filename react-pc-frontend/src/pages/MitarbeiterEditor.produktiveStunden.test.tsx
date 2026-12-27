import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => false }));

const CHEF = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null, email: null, telefon: null, festnetz: null,
    qualifikation: 'Meister', stundenlohn: null, geburtstag: null, eintrittsdatum: '2020-01-01', aktiv: true, fuehrtZeitkonto: false,
    abteilungIds: [], abteilungNames: null, hatAnmeldeCode: false, jahresUrlaub: 30, beschaeftigungsart: 'REGULAER',
    istGeschaeftsfuehrer: true, kalkulatorischerLohnMonat: 5000, geldwertVorteilMonat: null, produktiveStundenProWoche: 30,
    lohnart: 'STUNDENLOHN', festerMonatslohn: null, keineVerkaufbarenStunden: false,
};
const GESELLE = { ...CHEF, id: 5, vorname: 'Erika', nachname: 'Musterfrau', istGeschaeftsfuehrer: false, kalkulatorischerLohnMonat: null, produktiveStundenProWoche: null, stundenlohn: 20 };

const antwort = (body: unknown, ok = true) => Promise.resolve({ ok, status: ok ? 200 : 400, json: () => Promise.resolve(body) });
const anfragen: { url: string; init?: RequestInit }[] = [];

beforeEach(() => {
    anfragen.length = 0;
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        anfragen.push({ url, init });
        if (url.startsWith('/api/mitarbeiter/seite?')) return antwort({ eintraege: [CHEF, GESELLE], gesamt: 2, seite: 0, seitenGroesse: 24 });
        if (url === '/api/mitarbeiter/4' && !init?.method) return antwort(CHEF);
        if (url.startsWith('/api/mitarbeiter/') && init?.method === 'PUT') return antwort({ ...CHEF, ...JSON.parse(String(init.body)) });
        if (url === '/api/lohnabrechnungen/berechtigung') return antwort({ darfLohnSehen: true });
        if (url === '/api/lohn-stammdaten/minijob-grenzen') return antwort([]);
        if (url.startsWith('/api/zeitverwaltung/zeitkonten/')) return antwort({ mitarbeiterId: 4, fuehrtZeitkonto: false, eingerichtet: false, aktuell: null, letzteVersion: null, historie: [] });
        return antwort([]);
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const zeichne = (adresse = '/mitarbeiter') =>
    render(<MemoryRouter initialEntries={[adresse]}><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>);

async function bearbeite(nachname: string) {
    await userEvent.click(await screen.findByText(nachname, { exact: true }));
    await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
    return screen.findByRole('dialog');
}

const gesendet = () => JSON.parse(String(anfragen.find(a => a.init?.method === 'PUT')!.init!.body));

describe('MitarbeiterEditor – produktive Stunden pro Woche', () => {
    it('zeigt das Feld nur beim Geschäftsführer, neben dem Wunschlohn', async () => {
        zeichne();
        const dialog = await bearbeite('Mustermann');
        expect(within(dialog).getByRole('textbox', { name: /Produktive Stunden pro Woche/ })).toHaveValue('30');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        await userEvent.click(screen.getByRole('button', { name: /Zurück/ }));
        const zweiter = await bearbeite('Musterfrau');
        expect(within(zweiter).queryByRole('textbox', { name: /Produktive Stunden pro Woche/ })).toBeNull();
    });

    it('speichert die Wochenstunden mit Dezimalkomma und leer als null', async () => {
        zeichne();
        const dialog = await bearbeite('Mustermann');
        const feld = within(dialog).getByRole('textbox', { name: /Produktive Stunden pro Woche/ });
        await userEvent.clear(feld);
        await userEvent.type(feld, '32,5');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(true));
        expect(gesendet()).toMatchObject({ produktiveStundenProWoche: 32.5 });

        anfragen.length = 0;
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        await userEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        const wieder = await screen.findByRole('dialog');
        const feld2 = within(wieder).getByRole('textbox', { name: /Produktive Stunden pro Woche/ });
        await userEvent.clear(feld2);
        await userEvent.click(within(wieder).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(true));
        expect(gesendet().produktiveStundenProWoche).toBeNull();
    });

    it('lehnt mehr als 80 Stunden ab, ohne zu speichern', async () => {
        zeichne();
        const dialog = await bearbeite('Mustermann');
        const feld = within(dialog).getByRole('textbox', { name: /Produktive Stunden pro Woche/ });
        await userEvent.clear(feld);
        await userEvent.type(feld, '90');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Die Stunden pro Woche müssen zwischen 0 und 80 liegen.')).toBeVisible();
        expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(false);
    });

    it('nimmt die Angabe weg, wenn die Person kein Geschäftsführer mehr ist', async () => {
        zeichne();
        const dialog = await bearbeite('Mustermann');
        await userEvent.click(within(dialog).getByRole('checkbox', { name: /Geschäftsführer/ }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(anfragen.some(a => a.init?.method === 'PUT')).toBe(true));
        expect(gesendet().produktiveStundenProWoche).toBeNull();
    });

    it('öffnet über den Link aus dem Stundensatz-Rechner den Dialog am Feld', async () => {
        Element.prototype.scrollIntoView = vi.fn();
        zeichne('/mitarbeiter?mitarbeiterId=4&feld=produktive-stunden');
        const dialog = await screen.findByRole('dialog');
        const feld = within(dialog).getByRole('textbox', { name: /Produktive Stunden pro Woche/ });
        await waitFor(() => expect(feld).toHaveFocus());
    });
});
