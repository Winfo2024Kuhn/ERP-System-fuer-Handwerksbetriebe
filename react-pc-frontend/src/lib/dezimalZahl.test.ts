import { describe, expect, it } from 'vitest';
import { formatBetrag, formatEur, formatProzent, parseDecimal, rundeAufCent } from './dezimalZahl';

/**
 * Tests fuer das tolerante Lesen getippter Zahlen und die Euro-Anzeige.
 *
 * Hintergrund: Das Eingabefeld zeigte den Wert mit Punkt als Dezimaltrenner
 * ("1234.56"), waehrend der Parser jeden Punkt als Tausendertrenner entfernte.
 * Reinklicken und wieder Rausklicken machte aus 1.234,56 den Wert 123456 --
 * ohne dass der Nutzer etwas getippt hatte.
 */
describe('parseDecimal', () => {
    it('macht aus einem unveraendert uebernommenen Feldwert nicht das Hundertfache', () => {
        // So steht ein Betrag mit Tausenderpunkt im Feld, wenn man nur reinklickt.
        expect(parseDecimal('1.234,56')).toBe(1234.56);
    });

    it('liest deutsche Schreibweise mit Tausenderpunkt und Komma', () => {
        expect(parseDecimal('1.234,56')).toBe(1234.56);
        expect(parseDecimal('1.234.567,89')).toBe(1234567.89);
        expect(parseDecimal('0,50')).toBe(0.5);
    });

    it('liest Punkte als Tausendertrenner, wenn kein Komma da ist', () => {
        expect(parseDecimal('1.234')).toBe(1234);
        expect(parseDecimal('1.234.567')).toBe(1234567);
    });

    it('liest englische Schreibweise und ganze Zahlen', () => {
        expect(parseDecimal('1234.56')).toBe(1234.56);
        expect(parseDecimal('1234')).toBe(1234);
        expect(parseDecimal('0.5')).toBe(0.5);
    });

    it('liest negative Betraege fuer Abschlaege', () => {
        expect(parseDecimal('-10,00')).toBe(-10);
        expect(parseDecimal('-1.500,50')).toBe(-1500.5);
    });

    it('ignoriert Leerzeichen am Rand', () => {
        expect(parseDecimal('  42,00  ')).toBe(42);
    });

    it('gibt null zurueck, wenn nichts Brauchbares drinsteht', () => {
        expect(parseDecimal('')).toBeNull();
        expect(parseDecimal('   ')).toBeNull();
        expect(parseDecimal('abc')).toBeNull();
        expect(parseDecimal('12abc')).toBeNull();
        expect(parseDecimal('-')).toBeNull();
        expect(parseDecimal(',')).toBeNull();
    });
});


describe('formatEur', () => {
    it('schreibt Betraege als Euro in deutscher Schreibweise', () => {
        // NBSP vor dem Euro-Zeichen, deshalb kein harter String-Vergleich
        expect(formatEur(1234.5)).toMatch(/^1\.234,50\s€$/);
        expect(formatEur(0)).toMatch(/^0,00\s€$/);
        expect(formatEur(164550.66)).toMatch(/^164\.550,66\s€$/);
        expect(formatEur(-4.5)).toMatch(/^-4,50\s€$/);
    });

    it('zeigt 0 statt "NaN €", wenn die Rechnung schiefging', () => {
        expect(formatEur(Number.NaN)).toMatch(/^0,00\s€$/);
        expect(formatEur(1 / 0)).toMatch(/^0,00\s€$/);
    });
});

describe('formatBetrag', () => {
    it('zeigt einen Gedankenstrich für fehlende oder kaputte Werte', () => {
        expect(formatBetrag(null)).toBe('–');
        expect(formatBetrag(undefined)).toBe('–');
        expect(formatBetrag(Number.NaN)).toBe('–');
    });

    it('schreibt Beträge deutsch mit zwei Stellen, ohne Euro-Zeichen', () => {
        expect(formatBetrag(0)).toBe('0,00');
        expect(formatBetrag(1234.5)).toBe('1.234,50');
        expect(formatBetrag(-50)).toBe('-50,00');
    });
});

describe('rundeAufCent', () => {
    it('rundet kaufmännisch auf Cent, auch negative Beträge symmetrisch', () => {
        expect(rundeAufCent(1.005)).toBe(1.01);
        expect(rundeAufCent(6.385)).toBe(6.39);
        expect(rundeAufCent(-2.345)).toBe(-2.35);
        expect(rundeAufCent(29.51)).toBe(29.51);
    });
});

describe('formatProzent', () => {
    it('schreibt Prozent mit Dezimalkomma, höchstens zwei Stellen, ohne überflüssige Nullen', () => {
        expect(formatProzent(20)).toBe('20\u00a0%');
        expect(formatProzent(2.5)).toBe('2,5\u00a0%');
        expect(formatProzent(2.1402)).toBe('2,14\u00a0%');
        expect(formatProzent(Number.NaN)).toBe('0\u00a0%');
    });
});
