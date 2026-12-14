import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useLieferantEmailDomains } from './useLieferantEmailDomains';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const antwort = (body: unknown, status = 200) => ({ ok: status < 400, status, json: () => Promise.resolve(body) }) as Response;
const HAUPT = 'musterstahl.example';
const HANDEL = 'musterstahl-handel.example';

afterEach(() => vi.unstubAllGlobals());

describe('useLieferantEmailDomains', () => {
    it('lädt nichts, solange kein Dialog offen ist, und nimmt die Haupt-Endung', () => {
        const fetchMock = vi.fn();
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantEmailDomains(7, HAUPT, null), { wrapper });
        expect(result.current).toEqual([HAUPT]);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('nimmt bis zur Antwort die Haupt-Endung, danach die Endungen vom Server', async () => {
        const fetchMock = vi.fn().mockResolvedValue(antwort({ domains: [HAUPT, HANDEL] }));
        vi.stubGlobal('fetch', fetchMock);
        const { result } = renderHook(() => useLieferantEmailDomains(7, HAUPT, 1), { wrapper });
        expect(result.current).toEqual([HAUPT]);
        await waitFor(() => expect(result.current).toEqual([HAUPT, HANDEL]));
        expect(fetchMock.mock.calls[0][0]).toBe('/api/lieferanten/7/email-domains');
    });

    it('lädt bei jedem neuen Öffnen neu', async () => {
        const fetchMock = vi.fn()
            .mockResolvedValueOnce(antwort({ domains: [HAUPT] }))
            .mockResolvedValueOnce(antwort({ domains: [HAUPT, HANDEL] }));
        vi.stubGlobal('fetch', fetchMock);
        const { result, rerender } = renderHook(({ runde }) => useLieferantEmailDomains(7, HAUPT, runde), { wrapper, initialProps: { runde: 1 } });
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1));
        rerender({ runde: 2 });
        await waitFor(() => expect(result.current).toEqual([HAUPT, HANDEL]));
        expect(fetchMock).toHaveBeenCalledTimes(2);
    });

    it('verwirft eine späte Antwort einer älteren Runde', async () => {
        let spaet: (r: Response) => void = () => {};
        const fetchMock = vi.fn()
            .mockImplementationOnce(() => new Promise<Response>(resolve => { spaet = resolve; }))
            .mockResolvedValueOnce(antwort({ domains: [HAUPT, 'musterstahl-lager.example'] }));
        vi.stubGlobal('fetch', fetchMock);
        const { result, rerender } = renderHook(({ runde }) => useLieferantEmailDomains(7, HAUPT, runde), { wrapper, initialProps: { runde: 1 } });
        rerender({ runde: 2 });
        await waitFor(() => expect(result.current).toEqual([HAUPT, 'musterstahl-lager.example']));
        await act(async () => {
            spaet(antwort({ domains: [HAUPT, HANDEL] }));
            await new Promise(r => setTimeout(r, 10));
        });
        expect(result.current).toEqual([HAUPT, 'musterstahl-lager.example']);
    });

    it('fällt bei Fehler auf die Haupt-Endung zurück und meldet es', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ message: 'Lieferant nicht gefunden.' }, 404)));
        const { result } = renderHook(() => useLieferantEmailDomains(7, HAUPT, 1), { wrapper });
        expect(await screen.findByText('Die E-Mail-Endungen des Lieferanten konnten nicht geladen werden.')).toBeVisible();
        expect(result.current).toEqual([HAUPT]);
    });

    it('liefert ohne Haupt-Endung und ohne Server-Endungen eine leere Liste', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ domains: [] })));
        const { result } = renderHook(() => useLieferantEmailDomains(7, '', 1), { wrapper });
        expect(result.current).toEqual([]);
        await waitFor(() => expect(result.current).toEqual([]));
    });
});
