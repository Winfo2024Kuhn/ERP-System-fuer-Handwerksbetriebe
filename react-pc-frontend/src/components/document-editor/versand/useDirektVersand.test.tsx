import { act, renderHook, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { useDirektVersand } from './useDirektVersand';

describe('useDirektVersand', () => {
    it('zweimal starten im selben Tick ergibt einen Lauf', async () => {
        const aktion = vi.fn(() => Promise.resolve());
        const vorbereiten = vi.fn(() => Promise.resolve(true));
        const { result } = renderHook(() => useDirektVersand(aktion));

        await act(async () => {
            await Promise.all([result.current.starte(vorbereiten), result.current.starte(vorbereiten)]);
        });

        await waitFor(() => expect(result.current.laeuft).toBe(false));
        expect(vorbereiten).toHaveBeenCalledTimes(1);
        expect(aktion).toHaveBeenCalledTimes(1);
    });

    it('ist nach einem Fehler in vorbereiten wieder frei', async () => {
        const aktion = vi.fn(() => Promise.resolve());
        const { result } = renderHook(() => useDirektVersand(aktion));

        await act(async () => {
            await expect(result.current.starte(() => Promise.reject(new Error('kaputt')))).rejects.toThrow('kaputt');
        });
        expect(result.current.laeuft).toBe(false);
        expect(aktion).not.toHaveBeenCalled();

        await act(async () => { await result.current.starte(() => Promise.resolve(true)); });
        expect(aktion).toHaveBeenCalledTimes(1);
    });

    it('läuft, bis die Aktion fertig ist, und nimmt deren neueste Fassung', async () => {
        let fertig = () => { };
        const alt = vi.fn(() => Promise.resolve());
        const neu = vi.fn(() => new Promise<void>(ok => { fertig = ok; }));
        const { result, rerender } = renderHook(({ aktion }) => useDirektVersand(aktion), { initialProps: { aktion: alt } });

        await act(async () => {
            await result.current.starte(async () => { rerender({ aktion: neu }); return true; });
        });
        expect(alt).not.toHaveBeenCalled();
        expect(neu).toHaveBeenCalledTimes(1);
        expect(result.current.laeuft).toBe(true);

        await act(async () => { fertig(); });
        expect(result.current.laeuft).toBe(false);
    });
});
