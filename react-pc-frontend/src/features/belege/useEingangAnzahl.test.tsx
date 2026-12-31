import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { belegSeite, stubbeBelege } from './belegTestdaten';
import { useEingangAnzahl } from './useEingangAnzahl';

afterEach(() => vi.unstubAllGlobals());

it('holt die Zahlen aller Stapel und lädt sie auf Wunsch neu', async () => {
    let rechnungen = 3;
    stubbeBelege({ liste: () => belegSeite([]), eingang: () => ({ rechnungen, bons: 1 }) });
    const { result } = renderHook(() => useEingangAnzahl());
    expect(result.current.anzahl).toBeNull();
    await waitFor(() => expect(result.current.anzahl).toEqual({ bar: 0, barSumme: 0, rechnungen: 3, bons: 1 }));
    rechnungen = 2;
    act(() => result.current.neuLaden());
    await waitFor(() => expect(result.current.anzahl?.rechnungen).toBe(2));
});
