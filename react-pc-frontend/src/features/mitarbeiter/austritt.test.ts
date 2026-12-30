import { describe, expect, it } from 'vitest';
import { austrittBis, austrittHinweis, pruefeAustritt, setzeAktiv } from './austritt';

const HEUTE = '2026-12-30';

describe('austrittHinweis', () => {
    it('kündigt bei einem vergangenen Datum an, dass der Mitarbeiter mit dem Speichern nicht mehr aktiv ist', () => {
        expect(austrittHinweis({ austrittsdatum: '2026-12-29', aktiv: true }, HEUTE)).toBe('Das Datum ist schon vorbei. Mit dem Speichern ist der Mitarbeiter nicht mehr aktiv.');
    });
    it('schweigt am letzten Arbeitstag, bei künftigem Datum, ohne Datum und wenn er schon nicht aktiv ist', () => {
        expect(austrittHinweis({ austrittsdatum: HEUTE, aktiv: true }, HEUTE)).toBeNull();
        expect(austrittHinweis({ austrittsdatum: '2027-01-31', aktiv: true }, HEUTE)).toBeNull();
        expect(austrittHinweis({ austrittsdatum: '' }, HEUTE)).toBeNull();
        expect(austrittHinweis({ austrittsdatum: '2026-12-01', aktiv: false }, HEUTE)).toBeNull();
    });
});

describe('setzeAktiv', () => {
    it('nimmt beim Wiedereinschalten ein vergangenes Austrittsdatum heraus', () => {
        expect(setzeAktiv({ austrittsdatum: '2026-11-30', aktiv: false }, true, HEUTE)).toEqual({ aktiv: true, austrittsdatum: null });
    });
    it('lässt ein künftiges Datum stehen und fasst es beim Ausschalten nie an', () => {
        expect(setzeAktiv({ austrittsdatum: '2027-01-31', aktiv: false }, true, HEUTE)).toEqual({ aktiv: true });
        expect(setzeAktiv({ austrittsdatum: '2026-11-30' }, false, HEUTE)).toEqual({ aktiv: false });
    });
});

describe('pruefeAustritt', () => {
    it('lehnt ein Austrittsdatum vor dem Eintrittsdatum ab, denselben Tag nicht', () => {
        expect(pruefeAustritt('2026-05-01', '2026-04-30')).toBe('Das Austrittsdatum liegt vor dem Eintrittsdatum.');
        expect(pruefeAustritt('2026-05-01', '2026-05-01')).toBeNull();
        expect(pruefeAustritt(null, '2026-05-01')).toBeNull();
        expect(pruefeAustritt('2026-05-01', '')).toBeNull();
    });
});

describe('austrittBis', () => {
    it('nennt bei aktiven Mitarbeitern den letzten Tag, solange er nicht vorbei ist', () => {
        expect(austrittBis({ austrittsdatum: '2027-01-31', aktiv: true }, HEUTE)).toBe('bis 31.01.2027');
        expect(austrittBis({ austrittsdatum: HEUTE, aktiv: true }, HEUTE)).toBe('bis 30.12.2026');
        expect(austrittBis({ austrittsdatum: '2026-12-29', aktiv: true }, HEUTE)).toBeNull();
        expect(austrittBis({ austrittsdatum: '2027-01-31', aktiv: false }, HEUTE)).toBeNull();
        expect(austrittBis({ austrittsdatum: null, aktiv: true }, HEUTE)).toBeNull();
    });
});
