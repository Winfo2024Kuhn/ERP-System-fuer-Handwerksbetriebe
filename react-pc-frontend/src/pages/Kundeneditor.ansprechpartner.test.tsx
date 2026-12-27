import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi, afterEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import { Kundeneditor } from './Kundeneditor';

/** Reiter „Ansprechpartner“ in der Kundenakte: Zähler, Neuladen des Kopfs, Sperre. Nur Dummy-Daten. */
interface Person { id: number; vorname: string | null; nachname: string; hauptansprechpartner: boolean }
const leer = { anrede: null, aufgabe: null, telefon: null, mobiltelefon: null, email: null, notiz: null, geburtstag: null };
const MAX: Person = { ...leer, id: 1, vorname: 'Max', nachname: 'Mustermann', hauptansprechpartner: true };
const ERIKA: Person = { ...leer, id: 2, vorname: 'Erika', nachname: 'Musterfrau', hauptansprechpartner: false };

let personen: Person[];
let gesperrt: boolean;
let akteStatus: number;

const akte = () => {
    const haupt = personen.find(p => p.hauptansprechpartner);
    return {
        id: 7, kundennummer: '1007', name: 'Musterbau GmbH', strasse: 'Musterweg 1', plz: '12345', ort: 'Musterstadt',
        ansprechspartner: haupt ? `${haupt.vorname} ${haupt.nachname}` : null, ansprechpartnerAnzahl: personen.length,
        zahlungsziel: 8, kundenEmails: ['info@musterbau.example'], projekte: [], anfragen: [], geschaeftsdokumente: [],
        emailAnzahl: 0, notizen: [], gesperrt,
    };
};

beforeEach(() => {
    personen = [MAX, ERIKA];
    gesperrt = false;
    akteStatus = 200;
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        const json = (body: unknown, status = 200) => Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });
        if (url === '/api/kunden/7') return json(akte(), akteStatus);
        if (url === '/api/kunden/7/ansprechpartner/2/haupt') {
            personen = [{ ...ERIKA, hauptansprechpartner: true }, { ...MAX, hauptansprechpartner: false }];
            return json(personen);
        }
        if (url.startsWith('/api/kunden/7/ansprechpartner/') && init?.method === 'DELETE') {
            personen = personen.filter(p => !url.endsWith(`/${p.id}`));
            return json(null, 204);
        }
        if (url === '/api/kunden/7/ansprechpartner') return json(personen);
        if (url.startsWith('/api/kunden?')) return json({ kunden: [], gesamt: 0 });
        return json({}, 404);
    }));
});
afterEach(() => vi.unstubAllGlobals());

async function oeffneAkte(adresse = '/kunden?kundeId=7') {
    render(
        <ToastProvider><ConfirmProvider>
            <MemoryRouter initialEntries={[adresse]}><Kundeneditor /></MemoryRouter>
        </ConfirmProvider></ToastProvider>
    );
    await screen.findByRole('heading', { name: 'Musterbau GmbH' });
    return userEvent.setup();
}
const leiste = () => screen.getByTestId('kunde-reiterleiste');
const reiter = () => within(leiste()).getByRole('button', { name: /Ansprechpartner/ });

describe('Kundenakte – Reiter „Ansprechpartner“', () => {
    it('steht mit Zähler direkt nach „E-Mails“', async () => {
        await oeffneAkte();
        const texte = within(leiste()).getAllByRole('button').map(b => b.textContent);
        expect(texte.slice(0, 3)).toEqual(['E-Mails0', 'Ansprechpartner2', 'Projekte0']);
    });

    it('öffnet sich direkt über den Link aus dem Kalender', async () => {
        await oeffneAkte('/kunden?kundeId=7&tab=ansprechpartner');
        expect(await screen.findByRole('listitem', { name: 'Erika Musterfrau' })).toBeInTheDocument();
    });

    it('bleibt bei einem gesperrten Kunden auch über den Link zu', async () => {
        gesperrt = true;
        await oeffneAkte('/kunden?kundeId=7&tab=ansprechpartner');
        expect(within(leiste()).queryByRole('button', { name: /Ansprechpartner/ })).toBeNull();
        expect(screen.queryByRole('listitem', { name: 'Erika Musterfrau' })).toBeNull();
    });

    it('zeigt den neuen Hauptansprechpartner sofort in Kopf und Kontaktspalte', async () => {
        const user = await oeffneAkte();
        expect(screen.getAllByText('Max Mustermann')).toHaveLength(2);
        await user.click(reiter());
        await user.click(await screen.findByRole('button', { name: 'Erika Musterfrau als Hauptansprechpartner festlegen' }));
        // Karte, Kopf und Kontaktspalte.
        await waitFor(() => expect(screen.getAllByText('Erika Musterfrau')).toHaveLength(3));
        expect(screen.getByText('Erika Musterfrau ist jetzt Hauptansprechpartner.')).toBeInTheDocument();
        expect(screen.getByRole('listitem', { name: 'Max Mustermann' })).toBeInTheDocument();
    });

    it('zählt nach dem Löschen herunter und nimmt den Namen aus dem Kopf', async () => {
        const user = await oeffneAkte();
        await user.click(reiter());
        await user.click(await screen.findByRole('button', { name: 'Max Mustermann löschen' }));
        await user.click(await screen.findByRole('button', { name: 'Ansprechpartner löschen' }));
        await waitFor(() => expect(screen.queryByText('Max Mustermann')).toBeNull());
        expect(reiter()).toHaveTextContent('Ansprechpartner1');
    });

    it('meldet, wenn die Akte danach nicht neu geladen werden kann', async () => {
        const user = await oeffneAkte();
        await user.click(reiter());
        akteStatus = 500;
        await user.click(await screen.findByRole('button', { name: 'Erika Musterfrau als Hauptansprechpartner festlegen' }));
        expect(await screen.findByText('Der Kunde konnte nicht neu geladen werden. Name und Anrede oben sind noch der alte Stand.')).toBeInTheDocument();
    });

    it('fehlt bei gesperrten Kunden', async () => {
        gesperrt = true;
        await oeffneAkte();
        expect(within(leiste()).queryByRole('button', { name: /Ansprechpartner/ })).toBeNull();
    });
});
