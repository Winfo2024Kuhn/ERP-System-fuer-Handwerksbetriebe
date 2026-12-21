import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { Eingangsrechnung } from '../eingangsrechnung';
import { useUeberweisungsAuswahl } from './useUeberweisungsAuswahl';

const rechnung = (id: number, teil: Partial<Eingangsrechnung> = {}): Eingangsrechnung =>
    ({ id, betragBrutto: 100 * id, vorschlagGezahltBrutto: null, ueberweisungSperrgrund: null, ...teil }) as Eingangsrechnung;

describe('useUeberweisungsAuswahl', () => {
    const liste = [
        rechnung(1, { vorschlagGezahltBrutto: 98 }),
        rechnung(2),
        rechnung(3, { ueberweisungSperrgrund: 'Noch nicht genehmigt' }),
    ];

    it('wählt einzelne Rechnungen und rechnet die Summe mit dem Vorschlag', () => {
        const { result } = renderHook(() => useUeberweisungsAuswahl(liste));
        expect(result.current.kopf).toBe('keine');
        act(() => result.current.umschalten(1));
        act(() => result.current.umschalten(2));
        expect(result.current.anzahl).toBe(2);
        expect(result.current.summe).toBe(298);
        expect(result.current.kopf).toBe('alle');
        act(() => result.current.umschalten(2));
        expect(result.current.kopf).toBe('teil');
        expect(result.current.istGewaehlt(1)).toBe(true);
    });

    it('ignoriert gesperrte Rechnungen', () => {
        const { result } = renderHook(() => useUeberweisungsAuswahl(liste));
        act(() => result.current.umschalten(3));
        expect(result.current.anzahl).toBe(0);
        expect(result.current.ueberweisbar).toBe(2);
    });

    it('wählt mit dem Kopf-Haken alle überweisbaren und hebt sie wieder auf', () => {
        const { result } = renderHook(() => useUeberweisungsAuswahl(liste));
        act(() => result.current.alleUmschalten());
        expect(result.current.ids).toEqual([1, 2]);
        act(() => result.current.alleUmschalten());
        expect(result.current.anzahl).toBe(0);
    });

    it('vergisst Rechnungen, die nach dem Neuladen nicht mehr überweisbar sind', () => {
        const { result, rerender } = renderHook(({ items }) => useUeberweisungsAuswahl(items), { initialProps: { items: liste } });
        act(() => result.current.alleUmschalten());
        rerender({ items: [rechnung(1, { ueberweisungSperrgrund: 'Schon bezahlt' }), rechnung(2)] });
        expect(result.current.ids).toEqual([2]);
        act(() => result.current.aufheben());
        expect(result.current.anzahl).toBe(0);
    });

    it('behandelt fehlende Angabe vom Server als gesperrt', () => {
        const alt = { ...rechnung(4), ueberweisungSperrgrund: undefined };
        const { result } = renderHook(() => useUeberweisungsAuswahl([alt]));
        act(() => result.current.umschalten(4));
        expect(result.current.anzahl).toBe(0);
        expect(result.current.kopf).toBe('keine');
        expect(result.current.ueberweisbar).toBe(0);
    });
});
