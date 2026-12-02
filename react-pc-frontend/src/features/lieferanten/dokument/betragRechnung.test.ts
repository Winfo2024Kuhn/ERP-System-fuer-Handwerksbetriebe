import { describe, expect, it } from 'vitest';
import { betraegeAusEingabe, erkenneMwst } from './betragRechnung';

describe('betraegeAusEingabe', () => {
    it('rechnet aus Brutto Netto und MwSt', () => {
        expect(betraegeAusEingabe(19, 'brutto', 35.9)).toEqual({ netto: 30.17, brutto: 35.9, mwst: 5.73 });
    });

    it('rechnet aus Netto Brutto und MwSt', () => {
        expect(betraegeAusEingabe(19, 'netto', 100)).toEqual({ netto: 100, brutto: 119, mwst: 19 });
        expect(betraegeAusEingabe(7, 'netto', 10)).toEqual({ netto: 10, brutto: 10.7, mwst: 0.7 });
    });

    it('lässt bei 0 % Netto und Brutto gleich', () => {
        expect(betraegeAusEingabe(0, 'brutto', 42.5)).toEqual({ netto: 42.5, brutto: 42.5, mwst: 0 });
    });

    it('rechnet auch negative Beträge (Gutschrift)', () => {
        expect(betraegeAusEingabe(19, 'brutto', -119)).toEqual({ netto: -100, brutto: -119, mwst: -19 });
    });
});

describe('erkenneMwst', () => {
    it('erkennt den Standardsatz an Netto und Brutto', () => {
        expect(erkenneMwst(100, 119, 0.19)).toBe('19');
        expect(erkenneMwst(10, 10.7, null)).toBe('7');
        expect(erkenneMwst(50, 50, null)).toBe('0');
    });

    it('lässt einen Cent Rundung zu', () => {
        expect(erkenneMwst(30.17, 35.91, null)).toBe('19');
        expect(erkenneMwst(30.17, 35.89, null)).toBe('19');
    });

    it('wählt „gemischt“, wenn Netto und Brutto zu keinem Satz passen', () => {
        // ADAC-Vignette: 22 % SI und 19 % DE auf einer Rechnung
        expect(erkenneMwst(29.51, 35.9, 0.19)).toBe('gemischt');
    });

    it('nimmt ohne beide Beträge den gespeicherten Satz (Bruchteil)', () => {
        expect(erkenneMwst(null, 119, 0.07)).toBe('7');
        expect(erkenneMwst(100, null, 0)).toBe('0');
    });

    it('nimmt 19 %, wenn nichts bekannt ist oder der gespeicherte Satz kein Standardsatz ist', () => {
        expect(erkenneMwst(null, null, null)).toBe('19');
        expect(erkenneMwst(null, 50, 0.22)).toBe('19');
    });
});
