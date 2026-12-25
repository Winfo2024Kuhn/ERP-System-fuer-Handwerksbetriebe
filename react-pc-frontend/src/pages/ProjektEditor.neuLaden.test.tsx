import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../components/ui/toast';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import ProjektEditor from './ProjektEditor';

/** Neuladen des Projekts nach einer Änderung: Ein Fehler darf nicht still alte Zahlen stehen lassen. Nur Dummy-Daten. */

const PROJEKT_ID = 5;
const PROJEKT = {
    id: PROJEKT_ID, bauvorhaben: 'Geländer Musterweg', kunde: 'Max Mustermann', kundenId: 3,
    kundennummer: 'K-1003', auftragsnummer: 'A-2026-0005', anlegedatum: '2026-01-15',
    bruttoPreis: 1190, nettoPreis: 1000, bezahlt: false, abgeschlossen: false, kundenEmails: [],
    materialkosten: [{ id: 31, beschreibung: 'Dübel Musterset', betrag: 12.5 }],
    artikel: [], produktkategorien: [], zeiten: [], emails: [],
};

function antwort(body: unknown, status = 200) {
    return Promise.resolve({ ok: status < 400, status, json: () => Promise.resolve(body), text: () => Promise.resolve(JSON.stringify(body)) });
}

afterEach(() => {
    vi.restoreAllMocks();
});

describe('ProjektEditor: Neuladen nach einer Änderung', () => {
    it('meldet, wenn das Projekt nach dem Entfernen von Material nicht neu geladen werden kann', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        let geloescht = false;
        global.fetch = vi.fn((url: string, init?: RequestInit) => {
            const pfad = url.split('?')[0];
            if (init?.method === 'DELETE') {
                geloescht = true;
                return antwort({});
            }
            if (pfad === `/api/projekte/${PROJEKT_ID}`) return geloescht ? antwort({}, 500) : antwort(PROJEKT);
            if (pfad === `/api/projekte/${PROJEKT_ID}/nachkalkulation`) {
                return antwort({ netto: 1000, arbeitskosten: 0, material: 12.5, ergebnis: 987.5 });
            }
            if (pfad === '/api/projekte') return antwort({ projekte: [], gesamt: 0 });
            if (pfad.endsWith('/freigabe-status') || pfad.startsWith('/api/last-accessed/')) return antwort({});
            return antwort([]);
        }) as unknown as typeof fetch;
        const user = userEvent.setup();
        render(
            <MemoryRouter initialEntries={[`/projekte?projektId=${PROJEKT_ID}&tab=materialkosten`]}>
                <ConfirmProvider><ToastProvider><ProjektEditor /></ToastProvider></ConfirmProvider>
            </MemoryRouter>
        );

        await user.click(await screen.findByRole('button', { name: 'Dübel Musterset aus dem Projekt entfernen' }, { timeout: 5000 }));
        await user.click(await screen.findByRole('button', { name: 'Entfernen' }));

        expect(await screen.findByText(/Projekt konnte nicht neu geladen werden/)).toBeInTheDocument();
    });
});
