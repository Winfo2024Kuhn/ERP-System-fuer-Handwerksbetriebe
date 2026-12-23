import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useReiterInAdresse } from './useReiterInAdresse';

const REITER = ['email', 'ki', 'nummern'] as const;
const adresse = (hash: string) => {
    window.history.replaceState(null, '', `/${hash}`);
    window.dispatchEvent(new HashChangeEvent('hashchange'));
};

describe('useReiterInAdresse', () => {
    afterEach(() => window.history.replaceState(null, '', '/'));

    it('wechselt ohne offene Änderungen sofort und merkt sich den Reiter in der Adresse', () => {
        const { result } = renderHook(() => useReiterInAdresse(REITER, 'email'));
        act(() => result.current.wechsle('ki'));
        expect(result.current.aktiv).toBe('ki');
        expect(window.location.hash).toBe('#ki');
    });

    it('bleibt im Reiter, wenn die Rückfrage abgelehnt wird, auch bei einem Wechsel über die Adresse', async () => {
        window.history.replaceState(null, '', '/#nummern');
        const { result } = renderHook(() => useReiterInAdresse(REITER, 'email'));
        const fragen = vi.fn().mockResolvedValue(false);
        act(() => result.current.setVerlassenPruefung(fragen));
        const danach = vi.fn();
        await act(async () => result.current.wechsle('ki', danach));
        expect(result.current.aktiv).toBe('nummern');
        expect(danach).not.toHaveBeenCalled();
        await act(async () => adresse('#ki'));
        expect(fragen).toHaveBeenCalledTimes(2);
        expect(result.current.aktiv).toBe('nummern');
        expect(window.location.hash).toBe('#nummern');
    });

    it('wechselt nach Zustimmung und fragt beim selben Reiter nicht', async () => {
        window.history.replaceState(null, '', '/#nummern');
        const { result } = renderHook(() => useReiterInAdresse(REITER, 'email'));
        const fragen = vi.fn().mockResolvedValue(true);
        act(() => result.current.setVerlassenPruefung(fragen));
        act(() => result.current.wechsle('nummern'));
        expect(fragen).not.toHaveBeenCalled();
        act(() => result.current.wechsle('ki'));
        await waitFor(() => expect(result.current.aktiv).toBe('ki'));
    });
});
