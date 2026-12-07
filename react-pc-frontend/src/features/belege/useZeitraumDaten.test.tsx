import { act, render, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useZeitraumDaten } from './useZeitraumDaten';

afterEach(() => vi.unstubAllGlobals());

const huelle = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const optionen = { pfad: '/api/buchhaltung/kassenbuch', vonStart: '2026-12-01', bisStart: '2026-12-07', fehlertext: 'Das Kassenbuch konnte nicht geladen werden.' };

describe('useZeitraumDaten', () => {
    it('lädt erst, wenn der Reiter sichtbar ist, und bei jedem neuen Zeitraum', async () => {
        const fetchMock = vi.fn(async () => json({ saldo: 1 }));
        vi.stubGlobal('fetch', fetchMock);
        const { result, rerender } = renderHook(({ aktiv }) => useZeitraumDaten<{ saldo: number }>({ ...optionen, aktiv }),
            { wrapper: huelle, initialProps: { aktiv: false } });
        expect(fetchMock).not.toHaveBeenCalled();
        expect(result.current.laedt).toBe(false);

        rerender({ aktiv: true });
        expect(result.current.laedt).toBe(true);
        await waitFor(() => expect(result.current.daten).toEqual({ saldo: 1 }));
        expect(result.current.laedt).toBe(false);
        expect(String(fetchMock.mock.calls[0][0])).toBe('/api/buchhaltung/kassenbuch?von=2026-12-01&bis=2026-12-07');

        act(() => result.current.setVon('2026-11-01'));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
        expect(String(fetchMock.mock.calls[1][0])).toContain('von=2026-11-01');

        act(() => result.current.neuLaden());
        await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(3));
    });

    it('meldet einen Ladefehler als Toast', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => json({ message: 'Kassenbuch gerade nicht erreichbar.' }, 500)));
        function Probe() {
            useZeitraumDaten({ ...optionen, aktiv: true });
            return null;
        }
        render(<ToastProvider><Probe /></ToastProvider>);
        expect(await screen.findByText('Kassenbuch gerade nicht erreichbar.')).toBeInTheDocument();
    });
});
