import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ZuordnungModal } from './ZuordnungModal';

/** Während des Speicherns bleibt der Dialog offen und unverändert. Nur Dummy-Daten. */

vi.mock('./ui/toast', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn() }) }));
vi.mock('./ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: () => <div /> }));

const antwort = (body: unknown, status = 200) => ({ ok: status < 300, status, json: async () => body }) as Response;
let beantworte: (res: Response) => void;

beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn((url: string, init?: RequestInit) => {
        if (init?.method === 'POST') return new Promise<Response>(r => { beantworte = r; });
        if (url.includes('/geschaeftsdaten/')) return Promise.resolve(antwort({ id: 7, dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-7', betragNetto: 200, betragBrutto: 238 }));
        if (url.includes('/zuordnungen/')) return Promise.resolve(antwort([{ projektId: 30, projektName: 'Garage Musterweg', prozentanteil: 60, betrag: 120 }, { kostenstelleId: 3, kostenstelleName: 'Fuhrpark', prozentanteil: 40, betrag: 80 }]));
        return Promise.resolve(antwort({}, 404));
    }));
});
afterEach(() => vi.unstubAllGlobals());

describe('ZuordnungModal: gesperrt, solange gespeichert wird', () => {
    it.each([
        ['Abbrechen', () => userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))],
        ['X', () => userEvent.click(screen.getByRole('button', { name: 'Schließen' }))],
        ['Escape', () => userEvent.keyboard('{Escape}')],
    ])('%s schließt erst wieder, wenn die Antwort da ist', async (_, schliesse) => {
        const onClose = vi.fn();
        const onSuccess = vi.fn();
        render(<ZuordnungModal geschaeftsdokumentId={7} belegLeiste={<button type="button">RE-8</button>} onClose={onClose} onSuccess={onSuccess} />);
        await screen.findByText('120,00 €');
        const bedienbar = [
            ...screen.getAllByRole('spinbutton'), ...screen.getAllByRole('textbox'),
            ...['RE-8', 'Prozentual', 'Absolut', 'Projekt hinzufügen...', 'Kostenstelle...', 'Abbrechen', 'Schließen'].map(name => screen.getByRole('button', { name })),
        ];
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await schliesse();
        expect(onClose).not.toHaveBeenCalled();
        bedienbar.forEach(element => expect(element).toBeDisabled());

        beantworte(antwort({ message: 'Server macht Pause.' }, 500));
        await waitFor(() => bedienbar.forEach(element => expect(element).toBeEnabled()));
        await schliesse();
        expect(onClose).toHaveBeenCalledOnce();
        expect(onSuccess).not.toHaveBeenCalled();
    });
});
