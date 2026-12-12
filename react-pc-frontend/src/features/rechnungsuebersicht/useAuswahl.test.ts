import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { useAuswahl } from './useAuswahl';

describe('useAuswahl', () => {
    it('schaltet einzelne IDs und alle auf einmal um', () => {
        const { result } = renderHook(() => useAuswahl());

        act(() => result.current.umschalten(1));
        expect([...result.current.ids]).toEqual([1]);
        expect(result.current.alleGewaehlt([1, 2])).toBe(false);

        act(() => result.current.alleUmschalten([1, 2]));
        expect([...result.current.ids]).toEqual([1, 2]);
        expect(result.current.alleGewaehlt([1, 2])).toBe(true);

        act(() => result.current.alleUmschalten([1, 2]));
        expect(result.current.ids.size).toBe(0);

        act(() => result.current.umschalten(2));
        act(() => result.current.umschalten(2));
        expect(result.current.ids.size).toBe(0);
    });

    it('gilt bei leerer Liste nie als „alle gewählt“ und lässt sich leeren', () => {
        const { result } = renderHook(() => useAuswahl());
        expect(result.current.alleGewaehlt([])).toBe(false);

        act(() => result.current.umschalten(5));
        act(() => result.current.leeren());
        expect(result.current.ids.size).toBe(0);
    });
});
