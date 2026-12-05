import { act, renderHook, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { useLohnabrechnungen } from './useLohnabrechnungen';

type Antwort = { ok: boolean; json: () => Promise<unknown> };
const offen: Record<string, (a: Antwort) => void> = {};
const urls: string[] = [];

beforeEach(() => {
    urls.length = 0;
    global.fetch = vi.fn((url: string, init?: RequestInit) => {
        urls.push(url);
        return new Promise((resolve, reject) => {
            offen[url] = resolve;
            init?.signal?.addEventListener('abort', () => reject(new DOMException('abgebrochen', 'AbortError')));
        });
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>;
const MAX = { id: 4 };
const ERIKA = { id: 5 };
const liste = (id: number) => [{ id, jahr: 2026, monat: 3 }];

describe('useLohnabrechnungen', () => {
    it('lädt nichts, solange der Reiter zu ist, der Benutzer keine Löhne sehen darf oder niemand gewählt ist', () => {
        renderHook(() => useLohnabrechnungen(false, true, MAX), { wrapper });
        renderHook(() => useLohnabrechnungen(true, false, MAX), { wrapper });
        renderHook(() => useLohnabrechnungen(true, true, null), { wrapper });
        expect(urls).toEqual([]);
    });

    it('zeigt die Ladeanzeige sofort beim Öffnen und danach die Liste', async () => {
        const { result, rerender } = renderHook(({ auf }) => useLohnabrechnungen(auf, true, MAX), { wrapper, initialProps: { auf: false } });
        expect(result.current.laedt).toBe(false);
        rerender({ auf: true });
        expect(result.current.laedt).toBe(true);
        expect(urls).toEqual(['/api/lohnabrechnungen/mitarbeiter/4']);
        await act(async () => offen['/api/lohnabrechnungen/mitarbeiter/4']({ ok: true, json: () => Promise.resolve(liste(1)) }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(result.current.lohnabrechnungen).toEqual(liste(1));
    });

    it('verwirft die späte Antwort des vorher gewählten Mitarbeiters', async () => {
        const { result, rerender } = renderHook(({ m }) => useLohnabrechnungen(true, true, m), { wrapper, initialProps: { m: MAX } });
        rerender({ m: ERIKA });
        await act(async () => offen['/api/lohnabrechnungen/mitarbeiter/5']({ ok: true, json: () => Promise.resolve(liste(5)) }));
        await act(async () => offen['/api/lohnabrechnungen/mitarbeiter/4']({ ok: true, json: () => Promise.resolve(liste(4)) }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        expect(result.current.lohnabrechnungen).toEqual(liste(5));
    });

    it('meldet einen Fehler als Toast und beendet die Ladeanzeige', async () => {
        const { result } = renderHook(() => useLohnabrechnungen(true, true, MAX), { wrapper });
        await act(async () => offen['/api/lohnabrechnungen/mitarbeiter/4']({ ok: false, json: () => Promise.resolve({}) }));
        expect(await screen.findByText('Lohnabrechnungen konnten nicht geladen werden.')).toBeVisible();
        expect(result.current.laedt).toBe(false);
    });

    it('behält die Filter, bis sie geändert werden', () => {
        const { result } = renderHook(() => useLohnabrechnungen(false, true, MAX), { wrapper });
        expect([result.current.filterJahr, result.current.filterMonat]).toEqual(['alle', 'alle']);
        act(() => { result.current.setFilterJahr('2026'); result.current.setFilterMonat('3'); });
        expect([result.current.filterJahr, result.current.filterMonat]).toEqual(['2026', '3']);
    });

    it('lädt nach neuLaden erneut, ohne die Liste vorher zu leeren', async () => {
        const { result } = renderHook(() => useLohnabrechnungen(true, true, MAX), { wrapper });
        await act(async () => offen['/api/lohnabrechnungen/mitarbeiter/4']({ ok: true, json: () => Promise.resolve(liste(1)) }));
        await waitFor(() => expect(result.current.laedt).toBe(false));

        act(() => result.current.neuLaden());
        expect(urls).toEqual(['/api/lohnabrechnungen/mitarbeiter/4', '/api/lohnabrechnungen/mitarbeiter/4']);
        expect(result.current.lohnabrechnungen).toEqual(liste(1));
        await act(async () => offen['/api/lohnabrechnungen/mitarbeiter/4']({ ok: true, json: () => Promise.resolve(liste(2)) }));
        await waitFor(() => expect(result.current.lohnabrechnungen).toEqual(liste(2)));
    });
});
