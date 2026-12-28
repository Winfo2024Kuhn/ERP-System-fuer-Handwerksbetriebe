import { useEffect } from 'react';
import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useEmailVerlauf } from './useEmailVerlauf';
import { FRISCH_MS, gemerkterVerlauf, holeVerlauf } from './verlaufVorrat';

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

    it('zeigt einen vorgeladenen Verlauf schon im ersten Render, ohne zweiten Abruf', async () => {
        const fetchMock = vi.fn(() => Promise.resolve(new Response(JSON.stringify(verlauf(7)))));
        vi.stubGlobal('fetch', fetchMock);
        await holeVerlauf(7);
        const gesehen: boolean[] = [];
        renderHook(() => { const stand = useEmailVerlauf(7); gesehen.push(stand.laedt || !stand.verlauf); return stand; });
        await act(async () => {});
        expect(gesehen).not.toContain(true);
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('zeigt beim Wechsel auf eine vorgeladene Mail nie den alten oder gar keinen Verlauf', async () => {
        vi.stubGlobal('fetch', vi.fn((url: string) => Promise.resolve(new Response(JSON.stringify(verlauf(Number(url.split('/')[3])))))));
        await holeVerlauf(7);
        await holeVerlauf(8);
        const gesehen: Array<[number, number | undefined]> = [];
        const { rerender } = renderHook(({ id }) => {
            const stand = useEmailVerlauf(id);
            useEffect(() => { gesehen.push([id, stand.verlauf?.rootEmailId]); });
        }, { initialProps: { id: 7 } });
        rerender({ id: 8 });
        await act(async () => {});
        expect(gesehen.every(([id, wurzel]) => id === wurzel)).toBe(true);
    });

    it('holt einen älteren Verlauf still neu und tauscht ihn nur bei echter Änderung aus', async () => {
        vi.useFakeTimers({ toFake: ['Date'] });
        try {
            const neu = { ...verlauf(7), emails: [{ id: 9, direction: 'IN', attachments: [] }] };
            const antworten = [verlauf(7), verlauf(7), neu];
            vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(new Response(JSON.stringify(antworten.shift())))));
            const gemerkt = await holeVerlauf(7);

            vi.setSystemTime(Date.now() + FRISCH_MS + 1);
            const gleich = renderHook(() => useEmailVerlauf(7));
            expect(gleich.result.current.laedt).toBe(false);
            await waitFor(() => expect(antworten).toHaveLength(1));
            await act(async () => {});
            expect(gleich.result.current.verlauf).toBe(gemerkt);
            gleich.unmount();

            vi.setSystemTime(Date.now() + FRISCH_MS + 1);
            const geaendert = renderHook(() => useEmailVerlauf(7));
            expect(geaendert.result.current.verlauf).toEqual(verlauf(7));
            await waitFor(() => expect(geaendert.result.current.verlauf).toEqual(neu));
            expect(geaendert.result.current.laedt).toBe(false);
        } finally { vi.useRealTimers(); }
    });

    /** Stand: Mail 7 gewählt, ihr neuLaden festgehalten (Entwurf wird gerade gelöscht), dann Wechsel auf 8. */
    const wechselMitAltemNeuLaden = async () => {
        const offen: Array<{ url: string; antworte: (res: Response) => void }> = [];
        const fetchMock = vi.fn((url: string) => new Promise<Response>(antworte => { offen.push({ url, antworte }); }));
        vi.stubGlobal('fetch', fetchMock);
        const { result, rerender, unmount } = renderHook(({ id }) => useEmailVerlauf(id), { initialProps: { id: 7 } });
        await act(async () => { offen[0].antworte(new Response(JSON.stringify(verlauf(7)))); });
        const altesNeuLaden = result.current.neuLaden;
        rerender({ id: 8 });
        const antworteAuf8 = () => act(async () => { offen[1].antworte(new Response(JSON.stringify(verlauf(8)))); });
        return { result, unmount, altesNeuLaden, antworteAuf8, fetchMock };
    };

    it('ein spätes neuLaden der vorigen Mail stört den laufenden Abruf der neuen nicht', async () => {
        const { result, altesNeuLaden, antworteAuf8, fetchMock } = await wechselMitAltemNeuLaden();
        await act(async () => { void altesNeuLaden(); });
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(result.current).toMatchObject({ verlauf: null, laedt: true });
        await antworteAuf8();
        expect(result.current).toMatchObject({ verlauf: verlauf(8), laedt: false });
    });

    it('ein spätes neuLaden der vorigen Mail ersetzt den gezeigten Verlauf der neuen nicht', async () => {
        const { result, altesNeuLaden, antworteAuf8, fetchMock } = await wechselMitAltemNeuLaden();
        await antworteAuf8();
        await act(async () => { void altesNeuLaden(); });
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(result.current).toMatchObject({ verlauf: verlauf(8), laedt: false });
    });

    it('neuLaden nach dem Schließen der Ansicht lädt nichts mehr', async () => {
        const { result, unmount, antworteAuf8, fetchMock } = await wechselMitAltemNeuLaden();
        await antworteAuf8();
        const { neuLaden } = result.current;
        unmount();
        await act(async () => { void neuLaden(); });
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    /** Verlauf 7 liegt gemerkt, aber nicht mehr frisch vor; das stille Nachladen bekommt `antwort`. */
    const stillNachladen = async (antwort: () => Promise<Response>) => {
        vi.useFakeTimers({ toFake: ['Date'] });
        try {
            const antworten = [() => Promise.resolve(new Response(JSON.stringify(verlauf(7)))), antwort];
            vi.stubGlobal('fetch', vi.fn(() => antworten.shift()!()));
            await holeVerlauf(7);
            vi.setSystemTime(Date.now() + FRISCH_MS + 1);
            const { result } = renderHook(() => useEmailVerlauf(7));
            expect(result.current.verlauf).toEqual(verlauf(7));
            await waitFor(() => expect(antworten).toHaveLength(0));
            await act(async () => {});
            return result.current;
        } finally { vi.useRealTimers(); }
    };

    it.each([403, 404])('leert den gezeigten Verlauf, wenn das stille Nachladen %i meldet', async status => {
        const stand = await stillNachladen(() => Promise.resolve(new Response('', { status })));
        expect(stand).toMatchObject({ verlauf: null, laedt: false });
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it.each([
        ['der Server gestört ist', () => Promise.resolve(new Response('', { status: 503 }))],
        ['das Netz ausfällt', () => Promise.reject(new TypeError('offline'))],
    ])('lässt den gezeigten Verlauf beim stillen Nachladen stehen, wenn %s', async (_, antwort) => {
        const stand = await stillNachladen(antwort);
        expect(stand).toMatchObject({ verlauf: verlauf(7), laedt: false });
        expect(gemerkterVerlauf(7)).toEqual(verlauf(7));
    });
});
