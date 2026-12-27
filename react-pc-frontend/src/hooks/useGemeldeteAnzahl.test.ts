import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { useGemeldeteAnzahl } from './useGemeldeteAnzahl';

describe('useGemeldeteAnzahl', () => {
    it('zeigt zuerst die Zahl vom Server, danach die gemeldete', () => {
        const { result } = renderHook(() => useGemeldeteAnzahl('7', 3));
        expect(result.current.anzahl).toBe(3);
        act(() => result.current.melden(0));
        expect(result.current.anzahl).toBe(0);
    });

    it('nimmt für einen anderen Datensatz wieder die Zahl vom Server', () => {
        const { result, rerender } = renderHook(({ id, anzahl }: { id: string; anzahl?: number }) => useGemeldeteAnzahl(id, anzahl), { initialProps: { id: '7', anzahl: 3 as number | undefined } });
        act(() => result.current.melden(4));
        rerender({ id: '8', anzahl: undefined });
        expect(result.current.anzahl).toBe(0);
    });
});
