import { renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useDarfLohnSehen } from './useDarfLohnSehen';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const antworte = (status: number, body: unknown) => {
    global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify(body), { status }))) as unknown as typeof fetch;
};
afterEach(() => vi.restoreAllMocks());

describe('useDarfLohnSehen', () => {
    it('ist null, solange geprüft wird, und danach das Recht des Servers', async () => {
        antworte(200, { darfLohnSehen: true });
        const { result } = renderHook(() => useDarfLohnSehen(), { wrapper });
        expect(result.current).toBeNull();
        await waitFor(() => expect(result.current).toBe(true));
        expect(global.fetch).toHaveBeenCalledTimes(1);
    });

    it('zeigt bei einem Fehler nichts Lohnbezogenes und meldet ihn', async () => {
        antworte(500, {});
        const { result } = renderHook(() => useDarfLohnSehen(), { wrapper });
        await waitFor(() => expect(result.current).toBe(false));
        expect(await screen.findByText('Das Recht für Lohndaten konnte nicht geprüft werden.')).toBeVisible();
    });
});
