import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useEmailVerlauf } from './useEmailVerlauf';

const verlauf = (id: number) => ({ rootEmailId: id, focusedEmailId: id, emails: [] });

describe('useEmailVerlauf', () => {
    afterEach(() => { vi.unstubAllGlobals(); });

    it('lädt den Verlauf der gewählten Mail und zeigt solange „lädt“', async () => {
        let antworte!: (res: Response) => void;
        const fetchMock = vi.fn(() => new Promise<Response>(resolve => { antworte = resolve; }));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useEmailVerlauf(7));

        await waitFor(() => expect(result.current.laedt).toBe(true));
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/7/thread');
        await act(async () => { antworte(new Response(JSON.stringify(verlauf(7)))); });
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(result.current.verlauf).toEqual(verlauf(7));
    });

    it('liefert keinen Verlauf, wenn der Server ablehnt', async () => {
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response('', { status: 404 }))));
        const { result } = renderHook(() => useEmailVerlauf(7));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(result.current.verlauf).toBeNull();
    });

    it('verwirft die Antwort einer vorher gewählten Mail', async () => {
        const antworten = new Map<string, (res: Response) => void>();
        vi.stubGlobal('fetch', vi.fn((url: string) => new Promise<Response>(resolve => { antworten.set(url, resolve); })));
        const { result, rerender } = renderHook(({ id }) => useEmailVerlauf(id), { initialProps: { id: 7 } });
        rerender({ id: 8 });
        await act(async () => {
            antworten.get('/api/emails/8/thread')?.(new Response(JSON.stringify(verlauf(8))));
            antworten.get('/api/emails/7/thread')?.(new Response(JSON.stringify(verlauf(7))));
        });
        await waitFor(() => expect(result.current.verlauf).toEqual(verlauf(8)));
    });

    it('lädt nach dem Löschen eines Entwurfs neu', async () => {
        const fetchMock = vi.fn(() => Promise.resolve(new Response(JSON.stringify(verlauf(7)))));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useEmailVerlauf(7));
        await waitFor(() => expect(result.current.verlauf).not.toBeNull());
        await act(() => result.current.neuLaden());
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });
});
