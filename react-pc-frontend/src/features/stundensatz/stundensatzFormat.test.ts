import { describe, expect, it } from 'vitest';
import { formatProzent, formatStunden, lohnQuelleText, pluralWort } from './stundensatzFormat';

describe('formatStunden', () => {
    it('hängt „Std.“ an und rundet auf eine Stelle', () => {
        expect(formatStunden(1672.5)).toBe('1.672,5 Std.');
        expect(formatStunden(2080)).toBe('2.080 Std.');
    });

    it('zeigt 0 Std. statt „NaN“', () => {
        expect(formatStunden(Number.NaN)).toBe('0 Std.');
    });
});

describe('formatProzent', () => {
    it('schreibt Prozent mit Dezimalkomma ohne überflüssige Nullen', () => {
        expect(formatProzent(20)).toBe('20 %');
        expect(formatProzent(2.5)).toBe('2,5 %');
    });
});

describe('pluralWort', () => {
    it('nimmt nur bei genau 1 die Einzahl', () => {
        expect(pluralWort(1, 'Tag', 'Tage')).toBe('Tag');
        expect(pluralWort(0, 'Tag', 'Tage')).toBe('Tage');
        expect(pluralWort(3, 'Tag', 'Tage')).toBe('Tage');
    });
});

describe('lohnQuelleText', () => {
    it('sagt in Handwerker-Sprache, woher der Lohn kommt', () => {
        expect(lohnQuelleText('LOHNABRECHNUNG')).toBe('aus Lohnabrechnungen');
        expect(lohnQuelleText('KALKULATORISCH')).toBe('Unternehmerlohn');
        expect(lohnQuelleText('STUNDENLOHN_HOCHRECHNUNG')).toBe('Stundenlohn hochgerechnet');
        expect(lohnQuelleText('STAMMSTUNDENLOHN')).toBe('Stundenlohn aus Stammdaten');
        expect(lohnQuelleText('FESTER_MONATSLOHN')).toBe('Fester Monatslohn');
        expect(lohnQuelleText('MINIJOB_GRENZE')).toBe('Minijob-Grenze');
    });

    it('nennt bei hochgerechneten Lohnabrechnungen die Zahl der Monate, mit Einzahl bei 1', () => {
        expect(lohnQuelleText('LOHNABRECHNUNG_HOCHGERECHNET', 10)).toBe('aus 10 Lohnabrechnungen hochgerechnet');
        expect(lohnQuelleText('LOHNABRECHNUNG_HOCHGERECHNET', 1)).toBe('aus 1 Lohnabrechnung hochgerechnet');
    });
});
