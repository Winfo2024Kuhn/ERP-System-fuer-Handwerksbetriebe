import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useAbteilungen } from './useAbteilungen';

afterEach(() => vi.restoreAllMocks());
const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;

describe('useAbteilungen', () => {
    it('lädt die Abteilungen für den Bearbeiten-Dialog', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify([{ id: 1, name: 'Werkstatt' }]), { status: 200 }))) as unknown as typeof fetch;
        const { result } = renderHook(() => useAbteilungen(), { wrapper });
        await waitFor(() => expect(result.current).toEqual([{ id: 1, name: 'Werkstatt' }]));
        expect(global.fetch).toHaveBeenCalledWith('/api/abteilungen', expect.objectContaining({ signal: expect.any(AbortSignal) }));
    });

    it('bleibt bei einem Fehler leer', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response(null, { status: 500 }))) as unknown as typeof fetch;
        const { result } = renderHook(() => useAbteilungen(), { wrapper });
        await waitFor(() => expect(global.fetch).toHaveBeenCalled());
        expect(result.current).toEqual([]);
    });
});
