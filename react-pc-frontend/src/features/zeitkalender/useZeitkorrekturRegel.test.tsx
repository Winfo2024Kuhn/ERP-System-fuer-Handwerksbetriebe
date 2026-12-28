import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { useZeitkorrekturRegel } from './useZeitkorrekturRegel';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn() } }));
vi.mock('../../components/ui/toast', () => ({ useToast: () => toast }));

const antwort = (status: number, body: unknown) => new Response(JSON.stringify(body), { status });
const fetchMock = vi.fn();
beforeEach(() => {
    vi.clearAllMocks();
    fetchMock.mockReset().mockImplementation(async () => antwort(200, { heute: '2026-08-11', nurHeute: true }));
    vi.stubGlobal('fetch', fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

it('lädt die Regel für Benutzer ohne Admin-Recht', async () => {
    const { result } = renderHook(() => useZeitkorrekturRegel(false, '1/2026/8'));
    expect(result.current).toMatchObject({ regel: null, laedt: true, fehler: false });
    await waitFor(() => expect(result.current).toMatchObject({ regel: { heute: '2026-08-11', nurHeute: true }, laedt: false }));
    expect(fetchMock.mock.calls[0][0]).toBe('/api/zeitverwaltung/zeitkorrektur-regel');
});

it.each([['Admins', true, '1/2026/8'], ['kein Mitarbeiter gewählt', false, null]] as const)('fragt nie, auch nicht beim Neuladen: %s', (_name, admin, schluessel) => {
    const { result } = renderHook(() => useZeitkorrekturRegel(admin, schluessel));
    act(() => result.current.neuLaden());
    expect(result.current.laedt).toBe(false);
    expect(fetchMock).not.toHaveBeenCalled();
});

it('fragt beim Wechsel des Kalenders und beim Neuladen erneut (Seite über Mitternacht offen)', async () => {
    const { result, rerender } = renderHook(({ schluessel }) => useZeitkorrekturRegel(false, schluessel), { initialProps: { schluessel: '1/2026/8' } });
    await waitFor(() => expect(result.current.laedt).toBe(false));
    rerender({ schluessel: '1/2026/9' });
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(result.current.laedt).toBe(false));
    fetchMock.mockImplementation(async () => antwort(200, { heute: '2026-08-12', nurHeute: true }));
    act(() => result.current.neuLaden());
    await waitFor(() => expect(result.current.regel?.heute).toBe('2026-08-12'));
});

it.each([
    ['Serverfehler', () => antwort(500, {})],
    ['unbrauchbare Antwort', () => antwort(200, [])],
])('meldet einen Fehler als Toast: %s', async (_name, liefere) => {
    fetchMock.mockImplementation(async () => liefere());
    const { result } = renderHook(() => useZeitkorrekturRegel(false, '1/2026/8'));
    await waitFor(() => expect(result.current).toMatchObject({ regel: null, laedt: false, fehler: true }));
    expect(toast.error).toHaveBeenCalledWith('Es konnte nicht geprüft werden, ob du Zeiten ändern darfst. Bitte neu laden.');
});
