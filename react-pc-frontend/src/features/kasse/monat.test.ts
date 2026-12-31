import { describe, expect, it } from 'vitest';
import { istMonat, monatAus, monatsGrenzen, monatsText, verschiebeMonat } from './monat';

describe('Monat der Kasse', () => {
    it('erkennt nur echte Monate aus der Adresse', () => {
        expect(istMonat('2026-12')).toBe(true);
        for (const falsch of ['2026-13', '2026-00', '26-12', '', null, 'abc']) expect(istMonat(falsch)).toBe(false);
    });

    it('fällt ohne gültige Angabe auf den laufenden Monat zurück', () => {
        expect(monatAus('2026-03', '2026-12-30')).toBe('2026-03');
        expect(monatAus('quatsch', '2026-12-30')).toBe('2026-12');
    });

    it('blättert über den Jahreswechsel', () => {
        expect(verschiebeMonat('2026-12', 1)).toBe('2027-01');
        expect(verschiebeMonat('2026-01', -1)).toBe('2025-12');
    });

    it('nennt ersten und letzten Tag, auch im Schaltjahr', () => {
        expect(monatsGrenzen('2026-12')).toEqual({ von: '2026-12-01', bis: '2026-12-31' });
        expect(monatsGrenzen('2028-02')).toEqual({ von: '2028-02-01', bis: '2028-02-29' });
    });

    it('schreibt den Monat aus', () => {
        expect(monatsText('2026-03')).toBe('März 2026');
    });
});
