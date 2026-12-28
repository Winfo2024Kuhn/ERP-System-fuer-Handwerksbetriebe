import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import MitarbeiterEditor from './MitarbeiterEditor';

// Mitarbeiter ändern nur Admins. Alle anderen sehen Stammdaten, Dokumente und Notizen,
// mit Lohn-Recht auch Löhne und Lohnabrechnungen, aber keinen einzigen Knopf zum Ändern.

const rolle = vi.hoisted(() => ({ isAdmin: false, lohnRecht: false }));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: rolle.isAdmin, user: null }) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => true }));

const HINWEIS = 'Du kannst hier nur ansehen. Ändern können das nur Admins.';
const MAX = {
    id: 4, vorname: 'Max', nachname: 'Mustermann', strasse: null, plz: null, ort: null, email: null, telefon: null, festnetz: null,
    qualifikation: 'Meister', stundenlohn: 25, geburtstag: null, eintrittsdatum: '2020-01-01', aktiv: true, fuehrtZeitkonto: false,
    abteilungIds: [], abteilungNames: 'Werkstatt', hatAnmeldeCode: true, jahresUrlaub: 30,
};
const ABRECHNUNG = {
    id: 1, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null, jahr: 2026, monat: 3,
    originalDateiname: 'lohn.pdf', downloadUrl: '/api/lohnabrechnungen/1/download', bruttolohn: 3000, nettolohn: 2000,
    importDatum: '2026-04-01', status: 'IMPORTIERT', hatPdf: true, anzahlFassungen: 1,
};
const DOKUMENT = { id: 7, originalDateiname: 'Vertrag_Max.pdf', dateityp: 'application/pdf', dateigroesse: 20480, uploadDatum: '2026-03-02T10:00:00', dokumentGruppe: 'DIVERSE_DOKUMENTE', url: '/api/dateien/7' };

const antwort = (body: unknown) => Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(body) });
const schreibend: string[] = [];

beforeEach(() => {
    schreibend.length = 0;
    rolle.isAdmin = false;
    rolle.lohnRecht = false;
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        if (init?.method && init.method !== 'GET') schreibend.push(`${init.method} ${url}`);
        if (url.startsWith('/api/mitarbeiter/seite?')) return antwort({ eintraege: [MAX], gesamt: 1, seite: 0, seitenGroesse: 24 });
        if (url === '/api/mitarbeiter/4') return antwort(MAX);
        if (url === '/api/mitarbeiter/4/dokumente') return antwort([DOKUMENT]);
        if (url === '/api/mitarbeiter/4/notizen') return antwort([{ id: 9, inhalt: 'Schlüssel für Halle 2 bekommen', erstelltAm: '2026-03-05T08:30:00', mitarbeiterId: 4 }]);
        if (url === '/api/mitarbeiter/4/stundenlohn-historie') return antwort([{ id: 3, mitarbeiterId: 4, stundenlohn: 25, gueltigAb: '2024-01-01' }]);
        if (url === '/api/lohnabrechnungen/berechtigung') return antwort({ darfLohnSehen: rolle.lohnRecht || rolle.isAdmin });
        if (url === '/api/lohnabrechnungen/mitarbeiter/4') return antwort([ABRECHNUNG]);
        if (url.startsWith('/api/urlaub/uebertrag')) return antwort({ jahr: 2026, tage: 2.5, berechnet: 2.5, manuell: false, verfallsdatum: null });
        if (url.startsWith('/api/zeitverwaltung/zeitkonten/')) return antwort({ mitarbeiterId: 4, fuehrtZeitkonto: false, eingerichtet: false, aktuell: null, letzteVersion: null, historie: [] });
        return antwort([]);
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const zeichne = (adresse = '/mitarbeiter') => render(
    <MemoryRouter initialEntries={[adresse]}><ConfirmProvider><ToastProvider><MitarbeiterEditor /></ToastProvider></ConfirmProvider></MemoryRouter>,
);
const oeffneMax = async () => userEvent.click(await screen.findByText('Mustermann', { exact: true }));
const reiter = async (name: string) => userEvent.click(within(screen.getByTestId('mitarbeiter-reiterleiste')).getByRole('button', { name }));
const keinKnopf = (name: string | RegExp) => expect(screen.queryByRole('button', { name })).toBeNull();

describe('MitarbeiterEditor ohne Admin-Recht: nur ansehen', () => {
    it('zeigt Stammdaten, Dokumente und Notizen mit genau einem Hinweis und ohne Knöpfe zum Ändern', async () => {
        zeichne();
        await screen.findByText('Mustermann', { exact: true });
        keinKnopf('Neuer Mitarbeiter');
        await oeffneMax();

        expect(await screen.findByText(HINWEIS)).toBeVisible();
        expect(await screen.findByText('2,5 Tage')).toBeVisible();
        expect(screen.getAllByText(/Ändern können das nur Admins/)).toHaveLength(1);
        for (const name of ['Bearbeiten', /Mitarbeiter löschen/, 'QR-Code', 'Lohnabrechnungen']) keinKnopf(name);

        expect(await screen.findByText('Vertrag_Max.pdf')).toBeVisible();
        expect(screen.queryByText('Datei hochladen')).toBeNull();
        expect(document.querySelector('input[type="file"]')).toBeNull();
        await userEvent.click(screen.getByTitle('Vorschau'));
        const vorschau = await screen.findByRole('dialog', { name: 'Vertrag_Max.pdf' });
        await userEvent.click(within(vorschau).getByRole('button', { name: 'Vorschau schließen' }));

        await reiter('Notizen');
        expect(await screen.findByText('Schlüssel für Halle 2 bekommen')).toBeVisible();
        keinKnopf(/Neue Notiz/);
        keinKnopf('Notiz löschen');
        expect(schreibend).toEqual([]);
    });

    it('zeigt mit Lohn-Recht Lohnabrechnungen und Stundenlohn-Verlauf nur zum Ansehen', async () => {
        rolle.lohnRecht = true;
        zeichne();
        await oeffneMax();
        await screen.findByRole('button', { name: 'Lohnabrechnungen' });
        await reiter('Lohnabrechnungen');
        expect(await screen.findByText('März 2026')).toBeVisible();
        expect(screen.getByRole('button', { name: 'PDF ansehen' })).toBeVisible();
        expect(screen.getByRole('link', { name: 'PDF herunterladen' })).toBeVisible();
        keinKnopf('Lohnabrechnung nachtragen');
        keinKnopf('Lohnabrechnung bearbeiten');

        await reiter('Stundenlohn-Verlauf');
        expect(await screen.findByText('2024-01-01')).toBeVisible();
        keinKnopf('Neuer Eintrag');
        expect(screen.queryByRole('columnheader', { name: 'Aktionen' })).toBeNull();
    });

    it('öffnet über einen Link die Person, aber nicht das Fenster „Mitarbeiter bearbeiten“', async () => {
        zeichne('/mitarbeiter?mitarbeiterId=4&feld=produktive-stunden');
        expect(await screen.findByText(HINWEIS)).toBeVisible();
        expect(screen.getByRole('heading', { level: 1, name: 'Mustermann, Max' })).toBeVisible();
        expect(screen.queryByRole('dialog')).toBeNull();
    });
});

describe('MitarbeiterEditor als Admin', () => {
    it('zeigt alle Knöpfe zum Ändern und keinen Hinweis', async () => {
        rolle.isAdmin = true;
        zeichne();
        expect(await screen.findByRole('button', { name: 'Neuer Mitarbeiter' })).toBeVisible();
        await oeffneMax();
        for (const name of ['Bearbeiten', /Mitarbeiter löschen/, 'QR-Code']) expect(screen.getByRole('button', { name })).toBeVisible();
        expect(screen.getByText('Datei hochladen')).toBeVisible();
        expect(screen.queryByText(HINWEIS)).toBeNull();
        await reiter('Notizen');
        expect(screen.getByRole('button', { name: /Neue Notiz/ })).toBeVisible();
        expect(await screen.findByRole('button', { name: 'Notiz löschen' })).toBeInTheDocument();
        await reiter('Stundenlohn-Verlauf');
        expect(screen.getByRole('button', { name: 'Neuer Eintrag' })).toBeVisible();
    });

    it('öffnet über einen Link die Person und das Fenster „Mitarbeiter bearbeiten“', async () => {
        rolle.isAdmin = true;
        zeichne('/mitarbeiter?mitarbeiterId=4');
        expect(within(await screen.findByRole('dialog')).getByText('Mitarbeiter bearbeiten')).toBeVisible();
    });
});
