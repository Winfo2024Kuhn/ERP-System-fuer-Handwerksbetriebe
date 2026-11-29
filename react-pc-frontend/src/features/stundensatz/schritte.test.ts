import { describe, expect, it } from 'vitest';
import { SCHRITTE, leseJahr, leseSchritt, nachbarSchritt } from './schritte';

describe('SCHRITTE', () => {
    it('hat die fünf Schritte in Arbeitsreihenfolge', () => {
        expect(SCHRITTE.map(s => s.id)).toEqual(['leute', 'kosten', 'stunden', 'gewinn', 'ergebnis']);
        expect(SCHRITTE.map(s => s.titel)).toEqual(['Meine Leute', 'Laufende Kosten', 'Verkaufbare Stunden', 'Gewinn & Wagnis', 'Ergebnis']);
    });
});

describe('leseSchritt', () => {
    it('nimmt einen bekannten Schritt aus der Adresse', () => {
        expect(leseSchritt('kosten')).toBe('kosten');
    });

    it('fällt bei fehlendem oder unbekanntem Wert auf den ersten Schritt zurück', () => {
        expect(leseSchritt(null)).toBe('leute');
        expect(leseSchritt('<script>')).toBe('leute');
    });
});

describe('leseJahr', () => {
    it('nimmt ein Jahr zwischen 2000 und 2100', () => {
        expect(leseJahr('2025', 2026)).toBe(2025);
    });

    it('fällt bei fehlendem, kaputtem oder unmöglichem Jahr auf das aktuelle zurück', () => {
        expect(leseJahr(null, 2026)).toBe(2026);
        expect(leseJahr('abc', 2026)).toBe(2026);
        expect(leseJahr('1999', 2026)).toBe(2026);
        expect(leseJahr('2101', 2026)).toBe(2026);
        expect(leseJahr('2025.5', 2026)).toBe(2026);
    });
});

describe('nachbarSchritt', () => {
    it('liefert den vorherigen und nächsten Schritt, am Rand null', () => {
        expect(nachbarSchritt('leute', -1)).toBeNull();
        expect(nachbarSchritt('leute', 1)).toBe('kosten');
        expect(nachbarSchritt('ergebnis', 1)).toBeNull();
        expect(nachbarSchritt('ergebnis', -1)).toBe('gewinn');
    });
});
