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
    });
});
