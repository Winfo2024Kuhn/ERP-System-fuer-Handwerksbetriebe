import type { ReactNode } from 'react';
import { act, renderHook, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useStundensatzDaten } from './useStundensatzDaten';
import { testErgebnis } from './stundensatzTestdaten';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

afterEach(() => vi.unstubAllGlobals());

describe('useStundensatzDaten', () => {
    it('lädt das Jahr und zeigt bis dahin „lädt“', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(testErgebnis())));
        const { result } = renderHook(() => useStundensatzDaten(2026), { wrapper });
        expect(result.current.laedt).toBe(true);
        await waitFor(() => expect(result.current.ergebnis?.jahr).toBe(2026));
        expect(result.current.laedt).toBe(false);
    });

    it('verwirft die späte Antwort des alten Jahres', async () => {
        const offen = new Map<string, (r: Response) => void>();
        vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => new Promise<Response>(resolve => offen.set(url, resolve))));
        const { result, rerender } = renderHook(({ jahr }) => useStundensatzDaten(jahr), { wrapper, initialProps: { jahr: 2026 } });
        rerender({ jahr: 2025 });
        await act(async () => offen.get('/api/verrechnungslohn?jahr=2025')?.(antwort(testErgebnis({ jahr: 2025 }))));
        await act(async () => offen.get('/api/verrechnungslohn?jahr=2026')?.(antwort(testErgebnis({ jahr: 2026 }))));
        expect(result.current.ergebnis?.jahr).toBe(2025);
    });

    it('meldet einen Ladefehler als Toast und als Fehlerzustand', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ message: 'Nur für Admins.' }, 403)));
        const { result } = renderHook(() => useStundensatzDaten(2026), { wrapper });
        await waitFor(() => expect(result.current.fehler).toBe('Nur für Admins.'));
        expect(await screen.findByText('Nur für Admins.')).toBeVisible();
    });

    it('ersetzt den Stand durch das neu gerechnete Ergebnis einer Speicheraktion', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(testErgebnis())));
        const { result } = renderHook(() => useStundensatzDaten(2026), { wrapper });
        await waitFor(() => expect(result.current.ergebnis).not.toBeNull());
        let ok = false;
        await act(async () => { ok = await result.current.speichere(() => Promise.resolve(testErgebnis({ verkaufspreisProStunde: 99 }))); });
        expect(ok).toBe(true);
        expect(result.current.ergebnis?.verkaufspreisProStunde).toBe(99);
    });

    it('zeigt den Fehler einer Speicheraktion und lässt den Stand stehen', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort(testErgebnis())));
        const { result } = renderHook(() => useStundensatzDaten(2026), { wrapper });
        await waitFor(() => expect(result.current.ergebnis).not.toBeNull());
        let ok = true;
        await act(async () => { ok = await result.current.speichere(() => Promise.reject(new Error('Das Wagnis muss zwischen 0 und 50 % liegen.'))); });
        expect(ok).toBe(false);
        expect(await screen.findByText('Das Wagnis muss zwischen 0 und 50 % liegen.')).toBeVisible();
        expect(result.current.ergebnis?.verkaufspreisProStunde).toBe(41.84);
    });
});
