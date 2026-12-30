import { act, renderHook } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useGeladeneDaten } from './useGeladeneDaten';

/** Lader, dessen Antworten der Test selbst auslöst. */
function steuerbarerLader() {
    const offen: { signal: AbortSignal; loesen: (wert: string) => void; ablehnen: (e: unknown) => void }[] = [];
    const lader = (signal: AbortSignal) => new Promise<string>((loesen, ablehnen) => { offen.push({ signal, loesen, ablehnen }); });
    return { lader, offen };
}

describe('useGeladeneDaten', () => {
    it('lädt beim Einhängen und liefert die Daten', async () => {
        const { lader, offen } = steuerbarerLader();
        const { result } = renderHook(() => useGeladeneDaten('a', lader, vi.fn()));
        expect(result.current).toMatchObject({ daten: null, laedt: true, veraltet: false, fehler: null });
        await act(async () => { offen[0].loesen('A'); });
        expect(result.current).toMatchObject({ daten: 'A', laedt: false, veraltet: false, fehler: null });
    });

    it('behält bei neuem Schlüssel die alten Daten als veraltet und verwirft die späte alte Antwort', async () => {
        const { lader, offen } = steuerbarerLader();
        const { result, rerender } = renderHook(({ s }) => useGeladeneDaten(s, lader, vi.fn()), { initialProps: { s: 'a' } });
        await act(async () => { offen[0].loesen('A'); });

        rerender({ s: 'b' });
        expect(result.current).toMatchObject({ daten: 'A', laedt: true, veraltet: true });
        rerender({ s: 'c' });
        expect(offen[1].signal.aborted).toBe(true);
        await act(async () => { offen[1].loesen('B'); });
        expect(result.current).toMatchObject({ daten: 'A', laedt: true, veraltet: true });
        await act(async () => { offen[2].loesen('C'); });
        expect(result.current).toMatchObject({ daten: 'C', laedt: false, veraltet: false });
    });

    it('meldet einen Fehler als Text und per Rückruf, die alten Daten bleiben veraltet stehen', async () => {
        const { lader, offen } = steuerbarerLader();
        const melde = vi.fn();
        const { result, rerender } = renderHook(({ s }) => useGeladeneDaten(s, lader, melde), { initialProps: { s: 'a' } });
        await act(async () => { offen[0].loesen('A'); });
        rerender({ s: 'b' });
        await act(async () => { offen[1].ablehnen(new Error('Server sagt nein.')); });
        expect(result.current).toMatchObject({ daten: 'A', veraltet: true, laedt: false, fehler: 'Server sagt nein.' });
        expect(melde).toHaveBeenCalledWith('Server sagt nein.');
    });

    it('nimmt bei unbekanntem Fehler den Ersatztext und meldet abgebrochene Abfragen nicht', async () => {
        const { lader, offen } = steuerbarerLader();
        const melde = vi.fn();
        const { result, unmount } = renderHook(() => useGeladeneDaten('a', lader, melde, 'Laden hat nicht geklappt.'));
        await act(async () => { offen[0].ablehnen('kaputt'); });
        expect(result.current.fehler).toBe('Laden hat nicht geklappt.');
        act(() => result.current.neuLaden());
        unmount();
        await act(async () => { offen[1].ablehnen(new Error('zu spät')); });
        expect(melde).toHaveBeenCalledTimes(1);
    });

    it('lädt mit neuLaden erneut, ohne die Daten zu verwerfen', async () => {
        const { lader, offen } = steuerbarerLader();
        const { result } = renderHook(() => useGeladeneDaten('a', lader, vi.fn()));
        await act(async () => { offen[0].loesen('A'); });
        act(() => result.current.neuLaden());
        expect(result.current).toMatchObject({ daten: 'A', laedt: true, veraltet: false, fehler: null });
        await act(async () => { offen[1].loesen('A2'); });
        expect(result.current).toMatchObject({ daten: 'A2', laedt: false });
    });

    it('setzt mit ersetze eine Antwort vom Speichern ein, ohne neu zu laden', async () => {
        const { lader, offen } = steuerbarerLader();
        const { result } = renderHook(() => useGeladeneDaten('a', lader, vi.fn()));
        await act(async () => { offen[0].loesen('A'); });
        act(() => result.current.ersetze('Neu'));
        expect(result.current).toMatchObject({ daten: 'Neu', laedt: false, veraltet: false });
        expect(offen).toHaveLength(1);
    });

    it('lädt ohne Schlüssel nichts', () => {
        const { lader, offen } = steuerbarerLader();
        const { result } = renderHook(() => useGeladeneDaten(null, lader, vi.fn()));
        expect(offen).toHaveLength(0);
        expect(result.current).toMatchObject({ daten: null, laedt: false });
    });
});
