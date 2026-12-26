import type { ReactNode } from 'react';
import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { useSignaturVorschau } from './useSignaturVorschau';

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
interface Wert { text: string }

/** Lader, dessen Antworten der Test selbst freigibt. */
function steuerbar() {
    const offen: { wert: Wert; signal: AbortSignal; fertig: (html: string) => void; kaputt: () => void }[] = [];
    const laden = vi.fn((wert: Wert, signal: AbortSignal) => new Promise<string>((resolve, reject) => {
        offen.push({ wert, signal, fertig: resolve, kaputt: () => reject(new Error('Vorschau konnte nicht geladen werden.')) });
    }));
    return { offen, laden };
}
const warte = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));

describe('useSignaturVorschau', () => {
    beforeEach(() => { vi.useFakeTimers(); });
    afterEach(() => { vi.useRealTimers(); });

    it('lädt sofort, entprellt danach und lässt die alte Vorschau beim Laden stehen', async () => {
        const { offen, laden } = steuerbar();
        const { result, rerender } = renderHook(({ wert }) => useSignaturVorschau(wert, laden), { wrapper: huelle, initialProps: { wert: { text: 'a' } } });
        await warte(0);
        expect(laden).toHaveBeenCalledTimes(1);
        await act(async () => offen[0].fertig('<p>a</p>'));
        expect(result.current).toMatchObject({ html: '<p>a</p>', laedt: false });

        rerender({ wert: { text: 'ab' } });
        await warte(200);
        rerender({ wert: { text: 'abc' } });
        await warte(299);
        expect(laden).toHaveBeenCalledTimes(1);
        await warte(1);
        expect(laden).toHaveBeenCalledTimes(2);
        expect(laden.mock.calls[1][0]).toEqual({ text: 'abc' });
        expect(result.current).toMatchObject({ html: '<p>a</p>', laedt: true });
    });

    it('verwirft späte Antworten', async () => {
        const { offen, laden } = steuerbar();
        const { result, rerender } = renderHook(({ wert }) => useSignaturVorschau(wert, laden), { wrapper: huelle, initialProps: { wert: { text: 'alt' } } });
        await warte(0);
        rerender({ wert: { text: 'neu' } });
        await warte(300);
        expect(offen[0].signal.aborted).toBe(true);
        await act(async () => offen[1].fertig('<p>neu</p>'));
        await act(async () => offen[0].fertig('<p>alt</p>'));
        expect(result.current.html).toBe('<p>neu</p>');
    });

    it('meldet Fehler, behält die alte Vorschau und versucht es auf Wunsch erneut', async () => {
        const { offen, laden } = steuerbar();
        const { result } = renderHook(({ wert }) => useSignaturVorschau(wert, laden), { wrapper: huelle, initialProps: { wert: { text: 'a' } } });
        await warte(0);
        await act(async () => offen[0].kaputt());
        expect(result.current).toMatchObject({ fehler: true, laedt: false });
        act(() => result.current.erneut());
        await warte(0);
        expect(result.current).toMatchObject({ fehler: false, laedt: true });
        await act(async () => offen[1].fertig('<p>a</p>'));
        expect(result.current).toMatchObject({ html: '<p>a</p>', fehler: false });
    });
});
