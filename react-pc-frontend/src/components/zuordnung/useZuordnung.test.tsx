import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useZuordnung } from './useZuordnung';

const toast = vi.hoisted(() => ({ error: vi.fn(), info: vi.fn() }));
vi.mock('../ui/toast', () => ({ useToast: () => toast }));

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

afterEach(() => { vi.unstubAllGlobals(); vi.clearAllMocks(); });

describe.each([['Beleg', true], ['Lieferanten-Dokument', false]])('Ziel hinzufügen am %s', (_, istBeleg) => {
    it('nimmt dasselbe Projekt und dieselbe Kostenstelle nur einmal und sagt das', async () => {
        vi.stubGlobal('fetch', vi.fn(async (url: string) => json(url.includes('/zuordnungen/') ? [] : { id: 1, betragNetto: 100 })));
        const { result } = renderHook(() => useZuordnung({ id: 1, istBeleg, onGespeichert: vi.fn() }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        const projekt = { projektId: 5, projektName: 'Musterhaus' };
        const kostenstelle = { kostenstelleId: 5, kostenstelleName: 'Fuhrpark' };
        act(() => result.current.zielHinzufuegen(projekt));
        act(() => result.current.zielHinzufuegen(kostenstelle));
        expect(toast.info).not.toHaveBeenCalled();
        act(() => result.current.zielHinzufuegen(projekt));
        act(() => result.current.zielHinzufuegen(kostenstelle));
        expect(result.current.anteile).toHaveLength(2);
        expect(toast.info.mock.calls).toEqual([['Musterhaus ist schon dabei.'], ['Fuhrpark ist schon dabei.']]);
    });
});

describe('Der Server lehnt die Zuordnung ab', () => {
    it.each(['Prüf die Rechnung zuerst unter Belege.', 'Prüf die Rechnung zuerst in der Kasse.'])('zeigt seinen Satz: %s', async (satz) => {
        const onGespeichert = vi.fn();
        vi.stubGlobal('fetch', vi.fn(async (url: string) => url.endsWith('/beleg-zuordnen') ? json({ error: satz }, 400) : json(url.includes('/beleg-zuordnungen/') ? [] : { id: 1, betragNetto: 100 })));
        const { result } = renderHook(() => useZuordnung({ id: 1, istBeleg: true, onGespeichert }));
        await waitFor(() => expect(result.current.laedt).toBe(false));
        act(() => result.current.zielHinzufuegen({ projektId: 5, projektName: 'Musterhaus' }));
        await act(() => result.current.speichern());
        expect(toast.error.mock.calls).toEqual([[satz]]);
        expect(onGespeichert).not.toHaveBeenCalled();
        expect(result.current.anteile).toHaveLength(1);
    });
});
