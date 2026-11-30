import { describe, expect, it } from 'vitest';
import { differenzText, vergleichUeberschrift } from './satzVergleich';
import { testSatz } from './stundensatzTestdaten';

describe('differenzText', () => {
    it('nennt Euro und Prozent mit Vorzeichen', () => {
        expect(differenzText(testSatz({ differenzEuro: 11.63, differenzProzent: 16.2 }))).toMatch(/^\+11,63\s€ \/ \+16,2\s%$/);
        expect(differenzText(testSatz({ differenzEuro: -4.5, differenzProzent: -5 }))).toMatch(/^-4,50\s€ \/ -5\s%$/);
        expect(differenzText(testSatz({ differenzEuro: 0, differenzProzent: 0 }))).toMatch(/^0,00\s€ \/ 0\s%$/);
    });

    it('zeigt ohne bisherigen Satz einen Strich', () => {
        expect(differenzText(testSatz({ aktuellerSatz: null, differenzEuro: null, differenzProzent: null }))).toBe('–');
    });
});

describe('vergleichUeberschrift', () => {
    it('nennt die Zahl zu niedriger Sätze in Einzahl und Mehrzahl', () => {
        expect(vergleichUeberschrift(3)).toBe('3 Sätze liegen unter dem, was eine Stunde kosten muss.');
        expect(vergleichUeberschrift(1)).toBe('1 Satz liegt unter dem, was eine Stunde kosten muss.');
    });

    it('meldet ruhig, wenn alles passt', () => {
        expect(vergleichUeberschrift(0)).toBe('Alle Sätze passen.');
    });
});
