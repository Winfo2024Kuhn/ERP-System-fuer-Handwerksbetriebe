import { describe, expect, it } from 'vitest';
import { produktiveStundenLink, pruefeProduktiveStunden, wochenstundenText } from './produktiveStunden';

describe('pruefeProduktiveStunden', () => {
    it('nimmt ein leeres Feld als „keine Angabe“', () => {
        expect(pruefeProduktiveStunden('')).toEqual({ gueltig: true, wert: null });
        expect(pruefeProduktiveStunden('  ')).toEqual({ gueltig: true, wert: null });
    });

    it('nimmt ganze Zahlen und Dezimalkomma an', () => {
        expect(pruefeProduktiveStunden('30')).toEqual({ gueltig: true, wert: 30 });
        expect(pruefeProduktiveStunden('37,5')).toEqual({ gueltig: true, wert: 37.5 });
        expect(pruefeProduktiveStunden('0')).toEqual({ gueltig: true, wert: 0 });
        expect(pruefeProduktiveStunden('80')).toEqual({ gueltig: true, wert: 80 });
    });

    it('lehnt Werte außerhalb von 0 bis 80 ab', () => {
        expect(pruefeProduktiveStunden('80,5')).toEqual({ gueltig: false, meldung: 'Die Stunden pro Woche müssen zwischen 0 und 80 liegen.' });
        expect(pruefeProduktiveStunden('-1')).toEqual({ gueltig: false, meldung: 'Die Stunden pro Woche müssen zwischen 0 und 80 liegen.' });
    });

    it('lehnt mehr als zwei Nachkommastellen und unvollständige Zahlen ab', () => {
        expect(pruefeProduktiveStunden('30,125')).toMatchObject({ gueltig: false });
        expect(pruefeProduktiveStunden('30,')).toMatchObject({ gueltig: false });
        expect(pruefeProduktiveStunden('abc')).toMatchObject({ gueltig: false });
    });
});

describe('wochenstundenText', () => {
    it('schreibt die Stunden im deutschen Format mit geschütztem Leerzeichen', () => {
        expect(wochenstundenText(30)).toBe('30\u00a0Std./Woche');
        expect(wochenstundenText(37.5)).toBe('37,5\u00a0Std./Woche');
    });
});

describe('produktiveStundenLink', () => {
    it('öffnet den Mitarbeiter-Editor am Feld der Person', () => {
        expect(produktiveStundenLink(3)).toBe('/mitarbeiter?mitarbeiterId=3&feld=produktive-stunden');
    });
});
