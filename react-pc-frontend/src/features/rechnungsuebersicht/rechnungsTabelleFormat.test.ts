import { describe, expect, it } from 'vitest';
import { formatDatum, zeilenKlasse } from './rechnungsTabelleFormat';

describe('formatDatum', () => {
    it('zeigt deutsches Datum und bei fehlendem oder ungültigem Wert einen Strich', () => {
        expect(formatDatum('2025-03-12')).toBe('12.3.2025');
        expect(formatDatum(null)).toBe('–');
        expect(formatDatum(undefined)).toBe('–');
        expect(formatDatum('kein Datum')).toBe('–');
    });
});

describe('zeilenKlasse', () => {
    it('hinterlegt bezahlte Zeilen grün, andere weiß', () => {
        expect(zeilenKlasse(true)).toContain('bg-green-50/50');
        expect(zeilenKlasse(false)).toContain('bg-white');
        expect(zeilenKlasse(null)).toContain('bg-white');
    });
});
