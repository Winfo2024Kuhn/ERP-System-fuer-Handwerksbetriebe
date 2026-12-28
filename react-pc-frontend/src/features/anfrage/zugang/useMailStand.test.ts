import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useMailStand } from './useMailStand';

const stubAnfrage = (antwort: Response | Error) => {
    const abruf = vi.fn(() => (antwort instanceof Error ? Promise.reject(antwort) : Promise.resolve(antwort)));
    vi.stubGlobal('fetch', abruf);
    return abruf;
};
afterEach(() => { vi.unstubAllGlobals(); });

describe('useMailStand', () => {
    it('zählt nach, bis die Seite die Anfrage selbst neu geladen hat', async () => {
        const abruf = stubAnfrage(new Response(JSON.stringify({ id: 8, emailAnzahl: 3 })));
        const { result, rerender } = renderHook(({ anfrage }) => useMailStand(anfrage), { initialProps: { anfrage: { id: 8, emailAnzahl: 2 } } });
        expect(result.current.emailAnzahl).toBe(2);
        act(() => result.current.zaehleNach());
        await waitFor(() => expect(result.current.emailAnzahl).toBe(3));
        expect(abruf).toHaveBeenCalledExactlyOnceWith('/api/anfragen/8');
        rerender({ anfrage: { id: 8, emailAnzahl: 4 } });
        expect(result.current.emailAnzahl).toBe(4);
    });

    it.each([
        ['Fehler vom Server', new Response('{}', { status: 500 })],
        ['Netzfehler', new TypeError('offline')],
    ])('behält bei „%s“ die alte Zahl', async (_fall, antwort) => {
        stubAnfrage(antwort);
        const anfrage = { id: 8, emailAnzahl: 2 };
        const { result } = renderHook(() => useMailStand(anfrage));
        await act(async () => { result.current.zaehleNach(); await new Promise(fertig => setTimeout(fertig, 0)); });
        expect(result.current.emailAnzahl).toBe(2);
    });

    it('neueMail ändert das Signal für den Reiter', () => {
        const anfrage = { id: 8 };
        const { result } = renderHook(() => useMailStand(anfrage));
        const vorher = result.current.signal;
        act(() => result.current.neueMail());
        expect(result.current.signal).not.toBe(vorher);
        expect(result.current.emailAnzahl).toBe(0);
    });
});
