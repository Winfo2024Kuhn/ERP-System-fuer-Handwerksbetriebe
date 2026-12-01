import { act, renderHook, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { useMitarbeiterDokumente, useMitarbeiterNotizen } from './useMitarbeiterAkte';

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider><ConfirmProvider>{children}</ConfirmProvider></ToastProvider>;
const antworten = (ok: (url: string, init?: RequestInit) => boolean, body: unknown = []) => {
    const fetchMock = vi.fn((url: string, init?: RequestInit) => Promise.resolve({ ok: ok(url, init), json: () => Promise.resolve(body) }));
    global.fetch = fetchMock as unknown as typeof fetch;
    return fetchMock;
};
afterEach(() => vi.restoreAllMocks());

describe('useMitarbeiterDokumente', () => {
    it('lädt die Dokumente der Person', async () => {
        antworten(() => true, [{ id: 1, originalDateiname: 'Vertrag.pdf' }]);
        const { result } = renderHook(() => useMitarbeiterDokumente(), { wrapper });
        await act(() => result.current.laden(4));
        expect(result.current.dokumente).toEqual([{ id: 1, originalDateiname: 'Vertrag.pdf' }]);
    });

    it('meldet einen Ladefehler als Toast', async () => {
        antworten(() => false);
        const { result } = renderHook(() => useMitarbeiterDokumente(), { wrapper });
        await act(() => result.current.laden(4));
        expect(await screen.findByText('Dokumente konnten nicht geladen werden.')).toBeVisible();
    });
});

describe('useMitarbeiterNotizen', () => {
    it('speichert nichts ohne Text', async () => {
        const fetchMock = antworten(() => true);
        const { result } = renderHook(() => useMitarbeiterNotizen(), { wrapper });
        act(() => result.current.setEntwurf('   '));
        let gespeichert = true;
        await act(async () => { gespeichert = await result.current.anlegen(4); });
        expect(gespeichert).toBe(false);
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('behält den Entwurf und meldet, wenn das Speichern scheitert', async () => {
        antworten((_url, init) => init?.method !== 'POST');
        const { result } = renderHook(() => useMitarbeiterNotizen(), { wrapper });
        act(() => result.current.setEntwurf('Neue Arbeitsschuhe'));
        let gespeichert = true;
        await act(async () => { gespeichert = await result.current.anlegen(4); });
        expect(gespeichert).toBe(false);
        expect(result.current.entwurf).toBe('Neue Arbeitsschuhe');
        expect(await screen.findByText('Notiz konnte nicht gespeichert werden.')).toBeVisible();
    });

    it('leert den Entwurf nach dem Speichern', async () => {
        antworten(() => true);
        const { result } = renderHook(() => useMitarbeiterNotizen(), { wrapper });
        act(() => result.current.setEntwurf('Neue Arbeitsschuhe'));
        let gespeichert = false;
        await act(async () => { gespeichert = await result.current.anlegen(4); });
        expect(gespeichert).toBe(true);
        expect(result.current.entwurf).toBe('');
    });
});
