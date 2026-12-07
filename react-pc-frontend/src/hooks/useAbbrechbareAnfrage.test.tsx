import { act, renderHook, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../components/ui/toast';
import { useAbbrechbareAnfrage } from './useAbbrechbareAnfrage';

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

/** Anfragen, die der Test einzeln beantwortet. */
function offeneAnfragen() {
    const offen: { signal: AbortSignal; antworte: (wert: string) => void; scheitere: (fehler: Error) => void }[] = [];
    const lade = vi.fn((signal: AbortSignal) => new Promise<string>((antworte, scheitere) => { offen.push({ signal, antworte, scheitere }); }));
    return { offen, lade };
}

describe('useAbbrechbareAnfrage', () => {
    it('fragt je Schlüssel einmal, verwirft späte Antworten und bricht beim Schließen ab', async () => {
        const { offen, lade } = offeneAnfragen();
        const onErgebnis = vi.fn();
        const { result, rerender, unmount } = renderHook(({ s }) => useAbbrechbareAnfrage(s, lade, onErgebnis, 'Ersatz'),
            { wrapper: huelle, initialProps: { s: 'a' as string | null } });
        expect(result.current.laedt).toBe(true);
        rerender({ s: 'b' });
        expect(offen[0].signal.aborted).toBe(true);
        await act(async () => offen[0].antworte('alt'));
        await act(async () => offen[1].antworte('neu'));
        expect(onErgebnis).toHaveBeenCalledTimes(1);
        expect(onErgebnis).toHaveBeenCalledWith('neu');
        expect(result.current).toMatchObject({ laedt: false, ergebnis: 'neu', fehler: null });

        rerender({ s: 'c' });
        unmount();
        expect(offen[2].signal.aborted).toBe(true);
    });

    it('meldet einen Fehler als Toast und in „fehler“', async () => {
        const { offen, lade } = offeneAnfragen();
        const { result } = renderHook(() => useAbbrechbareAnfrage('a', lade, vi.fn(), 'Ging gerade nicht.'), { wrapper: huelle });
        await act(async () => offen[0].scheitere(new Error('Die PDF ist mit einem Passwort geschützt.')));
        expect(result.current.fehler).toBe('Die PDF ist mit einem Passwort geschützt.');
        expect(screen.getByText('Die PDF ist mit einem Passwort geschützt.')).toBeVisible();
    });

    it('fragt ohne Schlüssel nichts', () => {
        const { lade } = offeneAnfragen();
        const { result } = renderHook(() => useAbbrechbareAnfrage(null, lade, vi.fn(), 'Ersatz'), { wrapper: huelle });
        expect(lade).not.toHaveBeenCalled();
        expect(result.current.laedt).toBe(false);
    });
});
