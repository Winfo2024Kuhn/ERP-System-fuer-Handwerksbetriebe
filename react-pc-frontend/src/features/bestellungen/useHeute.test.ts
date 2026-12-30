import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useHeute } from './useHeute';

const sichtbar = (stand: DocumentVisibilityState) => {
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue(stand);
    act(() => { document.dispatchEvent(new Event('visibilitychange')); });
};

describe('useHeute', () => {
    beforeEach(() => { vi.useFakeTimers({ now: new Date(2026, 9, 5, 22, 0) }); });
    afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

    it('springt weiter, wenn die Seite nach Mitternacht wieder sichtbar wird', () => {
        const { result } = renderHook(() => useHeute());
        vi.setSystemTime(new Date(2026, 9, 6, 7, 0));
        sichtbar('hidden');
        expect(result.current.heute.getDate()).toBe(5);
        sichtbar('visible');
        expect(result.current.heute.getDate()).toBe(6);
    });
    it('auch wenn das Fenster wieder den Fokus bekommt; nach dem Verlassen hört nichts mehr zu', () => {
        const weg = vi.spyOn(window, 'removeEventListener');
        const { result, unmount } = renderHook(() => useHeute());
        vi.setSystemTime(new Date(2026, 9, 6, 7, 0));
        act(() => { window.dispatchEvent(new Event('focus')); });
        expect(result.current.heute.getDate()).toBe(6);
        unmount();
        expect(weg).toHaveBeenCalledWith('focus', result.current.erneuere);
    });
    it('am selben Tag bleibt der Wert derselbe, damit nichts neu rechnet', () => {
        const { result } = renderHook(() => useHeute());
        const vorher = result.current.heute;
        vi.setSystemTime(new Date(2026, 9, 5, 23, 0));
        sichtbar('visible');
        act(() => result.current.erneuere());
        expect(result.current.heute).toBe(vorher);
    });
    it('erneuere() holt den neuen Tag sofort', () => {
        const { result } = renderHook(() => useHeute());
        vi.setSystemTime(new Date(2026, 9, 6, 0, 1));
        act(() => result.current.erneuere());
        expect(result.current.heute.getDate()).toBe(6);
    });
});
