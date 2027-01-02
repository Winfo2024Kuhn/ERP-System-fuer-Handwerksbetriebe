import { act, renderHook, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { useDokumentStornieren } from './useDokumentStornieren';

// Nur Dummy-Daten: Belegnummern, keine Personen.

const huelle = ({ children }: { children: ReactNode }) => (
    <ToastProvider><ConfirmProvider>{children}</ConfirmProvider></ToastProvider>
);

const antwort = (status: number, body?: unknown) =>
    new Response(body === undefined ? null : typeof body === 'string' ? body : JSON.stringify(body), { status });

const RECHNUNG = {
    id: 14, dokumentNummer: 'RE-2026-014', typ: 'RECHNUNG', datum: '2026-11-30',
    gebucht: true, storniert: false, bearbeitbar: false,
} as AusgangsGeschaeftsDokument;
const GUTSCHRIFT = { ...RECHNUNG, id: 15, dokumentNummer: 'GS-2026-002', typ: 'GUTSCHRIFT' } as AusgangsGeschaeftsDokument;

let fetchMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
    fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    vi.unstubAllGlobals();
});

function zeigeHook() {
    const neuLaden = vi.fn();
    const neueRechnungAnlegen = vi.fn(async () => {});
    const hook = renderHook(() => useDokumentStornieren({ neuLaden, neueRechnungAnlegen }), { wrapper: huelle });
    return { neuLaden, neueRechnungAnlegen, ...hook };
}

async function bestaetigen() {
    const dialog = await screen.findByRole('dialog');
    await userEvent.click(within(dialog).getByRole('button', { name: 'Stornieren' }));
}

describe('useDokumentStornieren', () => {
    it('storniert nach Rückfrage, meldet die Stornorechnung mit Knopf für die neue Rechnung und lädt neu', async () => {
        fetchMock.mockResolvedValue(antwort(200, { id: 900, dokumentNummer: 'ST-2026-001', typ: 'STORNO', hinweise: [] }));
        const { result, neuLaden, neueRechnungAnlegen } = zeigeHook();

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(RECHNUNG); });
        expect(await screen.findByText(/RE-2026-014 wirklich stornieren/)).toBeInTheDocument();
        await bestaetigen();
        await act(() => lauf);

        expect(fetchMock).toHaveBeenCalledWith('/api/ausgangs-dokumente/14/storno', { method: 'POST' });
        expect(screen.getByText('Stornorechnung ST-2026-001 wurde erstellt')).toBeInTheDocument();
        expect(neuLaden).toHaveBeenCalledTimes(1);

        await userEvent.click(screen.getByRole('button', { name: 'Neue Rechnung daraus erstellen' }));
        expect(neueRechnungAnlegen).toHaveBeenCalledWith(RECHNUNG);
    });

    it('warnt, wenn das Storno einer Gutschrift an der bezahlten Rechnung einen Nachlass hinterlässt', async () => {
        const hinweis = 'Die Rechnung RE-2026-014 ist mit 50,00 € Nachlass bezahlt. Prüf sie in den Offenen Posten.';
        fetchMock.mockResolvedValue(antwort(200, { id: 901, dokumentNummer: 'ST-2026-002', typ: 'STORNO', hinweis }));
        const { result } = zeigeHook();
        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(GUTSCHRIFT); });
        await bestaetigen();
        await act(() => lauf);
        expect(screen.getByRole('alert')).toHaveTextContent(hinweis);
    });

    it('bietet bei einer Gutschrift keine neue Rechnung an', async () => {
        fetchMock.mockResolvedValue(antwort(200, { id: 901, dokumentNummer: 'ST-2026-002', typ: 'STORNO' }));
        const { result } = zeigeHook();

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(GUTSCHRIFT); });
        await bestaetigen();
        await act(() => lauf);

        expect(screen.getByText('Storno ST-2026-002 zur Gutschrift wurde erstellt')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Neue Rechnung daraus erstellen' })).not.toBeInTheDocument();
    });

    it('zeigt die Hinweise des Servers weiter als eigene Meldungen', async () => {
        fetchMock.mockResolvedValue(antwort(200, {
            id: 900, dokumentNummer: 'ST-2026-001', typ: 'STORNO',
            hinweise: [{ art: 'MITSTORNIERT', text: 'Die Schlussrechnung SR-2026-003 wurde mitstorniert.' }],
        }));
        const { result } = zeigeHook();

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(RECHNUNG); });
        await bestaetigen();
        await act(() => lauf);

        expect(screen.getByText('Die Schlussrechnung SR-2026-003 wurde mitstorniert.')).toBeInTheDocument();
    });

    it('macht nichts, wenn die Rückfrage abgebrochen wird', async () => {
        const { result, neuLaden } = zeigeHook();

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(RECHNUNG); });
        const dialog = await screen.findByRole('dialog');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        await act(() => lauf);

        expect(fetchMock).not.toHaveBeenCalled();
        expect(neuLaden).not.toHaveBeenCalled();
    });

    it('zeigt die Meldung des Servers bei Ablehnung', async () => {
        fetchMock.mockResolvedValue(antwort(400, { message: 'Die Rechnung ist schon storniert.' }));
        const { result, neuLaden } = zeigeHook();

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(RECHNUNG); });
        await bestaetigen();
        await act(() => lauf);

        expect(screen.getByText('Stornierung fehlgeschlagen: Die Rechnung ist schon storniert.')).toBeInTheDocument();
        expect(neuLaden).not.toHaveBeenCalled();
    });

    it('meldet einen Netzwerkfehler', async () => {
        fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));
        vi.spyOn(console, 'error').mockImplementation(() => {});
        const { result } = zeigeHook();

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(RECHNUNG); });
        await bestaetigen();
        await act(() => lauf);

        expect(screen.getByText('Stornierung fehlgeschlagen')).toBeInTheDocument();
    });
});
