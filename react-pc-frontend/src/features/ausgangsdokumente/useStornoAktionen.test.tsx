import { act, renderHook, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { useStornoAktionen } from './useStornoAktionen';

// Nur Dummy-Daten: Belegnummern, keine Personen.

const huelle = ({ children }: { children: ReactNode }) => (
    <ToastProvider><ConfirmProvider>{children}</ConfirmProvider></ToastProvider>
);
const json = (body: unknown) => new Response(JSON.stringify(body), { status: 200 });

const RECHNUNG = {
    id: 14, dokumentNummer: 'RE-2026-014', typ: 'RECHNUNG', datum: '2026-11-30',
    gebucht: true, storniert: false, bearbeitbar: false,
} as AusgangsGeschaeftsDokument;

let fetchMock: ReturnType<typeof vi.fn>;
let openMock: ReturnType<typeof vi.fn>;

beforeEach(() => {
    fetchMock = vi.fn((url: string) => Promise.resolve(url.endsWith('/storno')
        ? json({ id: 900, dokumentNummer: 'ST-2026-001', typ: 'STORNO' })
        : json({ id: 20, dokumentNummer: 'RE-2026-020', typ: 'RECHNUNG' })));
    vi.stubGlobal('fetch', fetchMock);
    openMock = vi.fn(() => ({}) as Window);
    vi.spyOn(window, 'open').mockImplementation(openMock as unknown as typeof window.open);
});

afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
});

describe('useStornoAktionen', () => {
    it('legt über den Knopf in der Storno-Meldung die neue Rechnung an und öffnet sie', async () => {
        const neuLaden = vi.fn();
        const { result } = renderHook(() => useStornoAktionen({ kontext: { projektId: 7 }, neuLaden }), { wrapper: huelle });

        let lauf: Promise<void> = Promise.resolve();
        act(() => { lauf = result.current.stornieren(RECHNUNG); });
        await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Stornieren' }));
        await act(() => lauf);
        await userEvent.click(screen.getByRole('button', { name: 'Neue Rechnung daraus erstellen' }));

        expect(await screen.findByText('Neue Rechnung RE-2026-020 als Entwurf erstellt.')).toBeInTheDocument();
        expect(fetchMock).toHaveBeenLastCalledWith('/api/ausgangs-dokumente/14/neu-aus-storno', { method: 'POST' });
        expect(openMock).toHaveBeenCalledWith('/dokument-editor?projektId=7&dokumentId=20', '_blank');
        expect(neuLaden).toHaveBeenCalledTimes(2);
    });

    it('öffnet ein Dokument im Editor mit Projekt-Bezug', () => {
        const { result } = renderHook(() => useStornoAktionen({ kontext: { projektId: 7 }, neuLaden: vi.fn() }), { wrapper: huelle });

        act(() => result.current.oeffnen(20));

        expect(openMock).toHaveBeenCalledWith('/dokument-editor?projektId=7&dokumentId=20', '_blank');
    });
});
