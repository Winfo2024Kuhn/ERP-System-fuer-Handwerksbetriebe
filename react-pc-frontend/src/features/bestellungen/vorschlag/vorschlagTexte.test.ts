import { describe, expect, it } from 'vitest';
import { beleg } from '../ketteBeispiele.testdaten';
import { belegKurz, gutschriftWeg, unterschiedeText } from './vorschlagTexte';
import { option } from './vorschlaege.testdaten';

describe('belegKurz', () => {
    it('Art und Nummer, ohne die Art doppelt zu nennen', () => {
        expect(belegKurz(beleg(1, 'AUFTRAGSBESTAETIGUNG', '1184', null))).toBe('AB 1184');
        expect(belegKurz(beleg(1, 'AUFTRAGSBESTAETIGUNG', 'AB-26-1184', null))).toBe('AB-26-1184');
        expect(belegKurz(beleg(1, 'AUFTRAGSBESTAETIGUNG', 'Abruf 7', null))).toBe('AB Abruf 7');
        expect(belegKurz(beleg(3, 'AUFTRAGSBESTAETIGUNG', null, null))).toBe('AB 3.pdf');
        expect(belegKurz(beleg(1, 'RECHNUNG', 'RE-4711', null))).toBe('RE-4711');
        expect(belegKurz(beleg(1, 'RECHNUNG', null, null))).toBe('Rechnung 1.pdf');
    });
});

describe('unterschiedeText', () => {
    it('hängt an den Satz an, ohne Angaben endet er mit Punkt', () => {
        expect(unterschiedeText(['gleiche Artikel', '2 % günstiger'])).toBe(': gleiche Artikel, 2 % günstiger.');
        expect(unterschiedeText([])).toBe('.');
    });
});

describe('gutschriftWeg', () => {
    it('mit Aufteilung lässt sie sich zuordnen', () => {
        expect(gutschriftWeg(option())).toBe('zuordnen');
    });
    it('ohne Aufteilung: erst die offene Rechnung, sonst selbst', () => {
        expect(gutschriftWeg(option({ aufteilung: [], rechnung: beleg(9, 'RECHNUNG', 'RE-4711', null) }))).toBe('rechnung-zuerst');
        expect(gutschriftWeg(option({ aufteilung: [], rechnung: beleg(9, 'RECHNUNG', 'RE-4711', null, { zugeordnet: true }) }))).toBe('selbst');
    });
});
