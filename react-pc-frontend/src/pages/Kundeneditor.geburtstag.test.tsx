import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import { Kundeneditor } from './Kundeneditor';

/**
 * Der Listeneintrag (KundeListItemDto) trägt keinen Geburtstag. Bearbeiten muss deshalb mit der
 * vollständigen Akte arbeiten, sonst würde Speichern den Geburtstag löschen. Nur Dummy-Daten.
 */

const LISTENEINTRAG = { id: 7, kundennummer: '1007', name: 'Max Mustermann', plz: '12345', ort: 'Musterstadt' };
const AKTE = {
    ...LISTENEINTRAG, ansprechspartner: 'Erika Musterfrau', zahlungsziel: 8, kundenEmails: [], geburtstag: '1980-12-17',
    projekte: [], anfragen: [], geschaeftsdokumente: [], emailAnzahl: 0, notizen: [],
};

let akteAntworten: number[];
let gespeichert: Record<string, unknown>[];

beforeEach(() => {
    gespeichert = [];
    akteAntworten = [];
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        const json = (body: unknown, status = 200) => Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body) });
        if (url === '/api/kunden/7' && init?.method === 'PUT') {
            gespeichert.push(JSON.parse(String(init.body)));
            // Datenminimierung: Die Antwort aufs Speichern (KundeListItemDto) enthält keinen Geburtstag.
            const { geburtstag: _ohne, ...ohneGeburtstag } = AKTE;
            void _ohne;
            return json(ohneGeburtstag);
        }
        if (url === '/api/kunden/7') return json(AKTE, akteAntworten.shift() ?? 200);
        if (url.startsWith('/api/kunden?')) return json({ kunden: [LISTENEINTRAG], gesamt: 1 });
        return json({}, 404);
    }) as unknown as typeof fetch;
});

afterEach(() => vi.restoreAllMocks());

function renderSeite() {
    render(
        <ToastProvider>
            <MemoryRouter>
                <Kundeneditor />
            </MemoryRouter>
        </ToastProvider>
    );
}

describe('Kundeneditor – Geburtstag beim Bearbeiten', () => {
    it('holt vor dem Bearbeiten die Akte, auch wenn nur der Listeneintrag angezeigt wurde', async () => {
        const user = userEvent.setup();
        akteAntworten = [500];
        renderSeite();
        await user.click(await screen.findByText('Max Mustermann'));
        await user.click(await screen.findByRole('button', { name: /Bearbeiten/ }));

        expect(await screen.findByLabelText('Geburtstag')).toHaveTextContent('17.12.1980');
        await user.click(screen.getByRole('button', { name: 'Aktualisieren' }));
        await waitFor(() => expect(gespeichert).toHaveLength(1));
        expect(gespeichert[0].geburtstag).toBe('1980-12-17');
    });

    it('öffnet das Formular nicht, wenn die Akte nicht geladen werden kann', async () => {
        const user = userEvent.setup();
        akteAntworten = [500, 500];
        renderSeite();
        await user.click(await screen.findByText('Max Mustermann'));
        await user.click(await screen.findByRole('button', { name: /Bearbeiten/ }));

        expect(await screen.findByText('Kunde konnte nicht zum Bearbeiten geladen werden.')).toBeInTheDocument();
        expect(screen.queryByLabelText('Geburtstag')).not.toBeInTheDocument();
    });

    it('zeigt nach dem Speichern den neuen Geburtstag, auch wenn die Akte nicht neu geladen werden kann', async () => {
        const user = userEvent.setup();
        // Öffnen und Bearbeiten klappen, das Nachladen nach dem Speichern nicht.
        akteAntworten = [200, 200, 500];
        renderSeite();
        await user.click(await screen.findByText('Max Mustermann'));
        await user.click(await screen.findByRole('button', { name: /Bearbeiten/ }));
        await user.click(await screen.findByLabelText('Geburtstag'));
        const eingabe = screen.getByLabelText('Datum eingeben');
        await user.clear(eingabe);
        await user.type(eingabe, '24.12.1975');
        await user.click(screen.getByRole('button', { name: 'Übernehmen' }));
        await user.click(screen.getByRole('button', { name: 'Aktualisieren' }));

        await waitFor(() => expect(gespeichert).toHaveLength(1));
        expect(gespeichert[0].geburtstag).toBe('1975-12-24');
        expect(await screen.findByText('Geburtstag: 24.12.')).toBeInTheDocument();
    });

    it('ein zweites Bearbeiten direkt nach dem Speichern behält den Geburtstag', async () => {
        const user = userEvent.setup();
        renderSeite();
        await user.click(await screen.findByText('Max Mustermann'));
        await user.click(await screen.findByRole('button', { name: /Bearbeiten/ }));
        await user.click(await screen.findByRole('button', { name: 'Aktualisieren' }));
        await waitFor(() => expect(gespeichert).toHaveLength(1));
        expect(await screen.findByText('Geburtstag: 17.12.')).toBeInTheDocument();

        await user.click(screen.getByRole('button', { name: /Bearbeiten/ }));
        expect(await screen.findByLabelText('Geburtstag')).toHaveTextContent('17.12.1980');
        await user.click(screen.getByRole('button', { name: 'Aktualisieren' }));
        await waitFor(() => expect(gespeichert).toHaveLength(2));
        expect(gespeichert[1].geburtstag).toBe('1980-12-17');
    });
});
