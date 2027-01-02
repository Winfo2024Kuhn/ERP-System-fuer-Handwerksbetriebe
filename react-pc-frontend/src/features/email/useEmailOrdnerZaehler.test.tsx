import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useEmailOrdnerZaehler } from './useEmailOrdnerZaehler';

const json = (daten: unknown) => new Response(JSON.stringify(daten));

describe('useEmailOrdnerZaehler', () => {
    afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); });

    it('übernimmt ungelesene und Gesamtzahlen je Ordner und die Zahl der Entwürfe', async () => {
        vi.stubGlobal('fetch', vi.fn((url: string) => Promise.resolve(url === '/api/emails/drafts/count'
            ? json({ count: 2 })
            : json({ inboxCount: 4, spamCount: 1, newsletterCount: 3, trashCount: 5, taxAdvisorCount: 1, inboxTotal: 40, spamTotal: 12, taxAdvisorTotal: 7 }))));
        const { result } = renderHook(() => useEmailOrdnerZaehler());
        await act(() => result.current.laden());

        expect(result.current.zaehler).toMatchObject({ inbox: 4, spam: 1, newsletter: 3, trash: 5, drafts: 2, taxAdvisors: 1, sent: 0 });
        expect(result.current.gesamt).toMatchObject({ inbox: 40, spam: 12, drafts: 2, 'tax-advisors': 7 });
    });

    it('lässt die Zähler stehen, wenn der Server nicht antwortet', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.stubGlobal('fetch', vi.fn(() => Promise.reject(new TypeError('offline'))));
        const { result } = renderHook(() => useEmailOrdnerZaehler());
        await act(() => result.current.laden());
        expect(result.current.zaehler.inbox).toBe(0);
        expect(result.current.gesamt).toEqual({});
        // Keine Serverzahl: Die Seite zählt dann selbst.
        expect(result.current.ungelesenIm('inbox')).toBeNull();
    });

    it('nennt die Ungelesenen eines Ordners und senkt sie nach dem Lesen sofort, nie unter 0', async () => {
        vi.stubGlobal('fetch', vi.fn(() => Promise.resolve(json({ inboxCount: 4, taxAdvisorCount: 1 }))));
        const { result } = renderHook(() => useEmailOrdnerZaehler());
        await act(() => result.current.laden());
        expect(result.current.ungelesenIm('inbox')).toBe(4);
        act(() => result.current.alsGelesen('inbox', 1));
        expect(result.current.ungelesenIm('inbox')).toBe(3);
        act(() => result.current.alsGelesen('inbox'));
        expect(result.current.ungelesenIm('inbox')).toBe(0);
        act(() => result.current.alsGelesen('tax-advisors', 5));
        expect(result.current.ungelesenIm('tax-advisors')).toBe(0);
    });

    it('lässt eine Antwort von vor dem Lesen die frische Zahl nicht überschreiben', async () => {
        const antworten: ((r: Response) => void)[] = [];
        vi.stubGlobal('fetch', vi.fn((url: string) => url === '/api/emails/drafts/count'
            ? Promise.resolve(json({ count: 0 })) : new Promise<Response>(r => { antworten.push(r); })));
        const { result } = renderHook(() => useEmailOrdnerZaehler());
        let erste!: Promise<void>, alt!: Promise<void>, neu!: Promise<void>;
        act(() => { erste = result.current.laden(); });
        await act(async () => { antworten[0](json({ inboxCount: 4 })); await erste; });
        act(() => { alt = result.current.laden(); });
        act(() => { result.current.alsGelesen('inbox', 1); neu = result.current.laden(); });
        await act(async () => { antworten[1](json({ inboxCount: 4 })); await alt; });
        expect(result.current.ungelesenIm('inbox')).toBe(3);
        await act(async () => { antworten[2](json({ inboxCount: 2 })); await neu; });
        expect(result.current.ungelesenIm('inbox')).toBe(2);
    });
});
