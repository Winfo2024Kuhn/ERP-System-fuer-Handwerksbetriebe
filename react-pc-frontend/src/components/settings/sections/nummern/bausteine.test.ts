import { describe, expect, it } from 'vitest';
import { fuegeBausteinEin, loescheBausteinVorMarke, musterBausteine } from './bausteine';

describe('musterBausteine', () => {
    it('nennt Jahr, Monat und Kunden in Klartext mit Beispiel', () => {
        const texte = musterBausteine(2026).map((b) => b.text);
        expect(texte).toEqual(expect.arrayContaining(['Jahr 2026', 'Jahr 26', 'Monat', 'Kundennummer', 'Kunde im Jahr', 'Laufende Zahl 1', 'Laufende Zahl 0001', '-', '/', '.', '_']));
    });
});

describe('fuegeBausteinEin', () => {
    it('setzt an der Schreibmarke ein und stellt die Marke dahinter', () => {
        expect(fuegeBausteinEin('{JJJJ}{NR}', '-', 6, 6)).toEqual({ muster: '{JJJJ}-{NR}', marke: 7 });
    });

    it('ersetzt eine Markierung', () => {
        expect(fuegeBausteinEin('abc', '{MM}', 0, 3)).toEqual({ muster: '{MM}', marke: 4 });
    });

    it('rutscht nicht mitten in einen Baustein', () => {
        expect(fuegeBausteinEin('{JJJJ}{NR}', '/', 3, 3)).toEqual({ muster: '{JJJJ}/{NR}', marke: 7 });
    });

    it('tauscht laufende Zahl und Kunde im Jahr an ihrer Stelle, statt sie doppelt zu setzen', () => {
        expect(fuegeBausteinEin('{JJJJ}-{NR}-A', '{NR:4}', 0, 0)).toEqual({ muster: '{JJJJ}-{NR:4}-A', marke: 13 });
        expect(fuegeBausteinEin('{KJ}{NR}', '{KJ:3}', 8, 8)).toEqual({ muster: '{KJ:3}{NR}', marke: 6 });
    });
});

describe('loescheBausteinVorMarke', () => {
    it('löscht mit der Rücktaste den ganzen Baustein', () => {
        expect(loescheBausteinVorMarke('{JJJJ}-{NR:4}', 13)).toEqual({ muster: '{JJJJ}-', marke: 7 });
    });

    it('greift nicht bei normalen Zeichen', () => {
        expect(loescheBausteinVorMarke('{JJJJ}-', 7)).toBeNull();
        expect(loescheBausteinVorMarke('}', 1)).toBeNull();
    });
});
