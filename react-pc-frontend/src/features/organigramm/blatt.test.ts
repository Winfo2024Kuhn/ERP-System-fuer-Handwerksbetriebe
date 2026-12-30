import { describe, expect, it } from 'vitest';
import { blattMasse, klemmeInFlaeche, lesbarkeitsHinweis, umrechnen, zeichenflaeche } from './blatt';
import { testInhalt, testKarte, testVerbindung } from './testDaten';

describe('Blattmaße', () => {
  it('kennt die vier Formate und vertauscht bei Hoch', () => {
    expect(blattMasse('A4', 'QUER')).toMatchObject({ breite: 297, hoehe: 210, f: 1 });
    expect(blattMasse('A1', 'HOCH')).toMatchObject({ breite: 594, hoehe: 841 });
  });
  it('lässt Kopf, Fuß und Rand frei', () => {
    expect(zeichenflaeche('A4', 'QUER')).toEqual({ x: 10, y: 28, breite: 277, hoehe: 168 });
  });
  it('hält ein Rechteck vollständig in der Zeichenfläche', () => {
    const f = zeichenflaeche('A4', 'QUER');
    expect(klemmeInFlaeche({ x: -5, y: 500, breite: 40, hoehe: 20 }, f)).toEqual({ x: 10, y: 176, breite: 40, hoehe: 20 });
    expect(klemmeInFlaeche({ x: 0, y: 0, breite: 900, hoehe: 20 }, f)).toMatchObject({ x: 10, breite: 277 });
  });
});

describe('umrechnen', () => {
  const inhalt = testInhalt({
    format: 'A4',
    karten: [testKarte('a', 100, 40), testKarte('b', 100, 90)],
    verbindungen: [testVerbindung('a', 'b', { punkte: [{ x: 120, y: 60 }, { x: 120, y: 90 }] })],
  });
  it('rechnet Position, Größe, Schrift und Linie proportional um', () => {
    const neu = umrechnen(inhalt, 'A3', 'QUER');
    const s = 297 / 210;
    expect(neu.format).toBe('A3');
    expect(neu.schriftPt).toBeCloseTo(10 * s, 1);
    expect(neu.karten[0].breite).toBeCloseTo(40 * s, 1);
    const [erster, zweiter] = neu.verbindungen[0].punkte;
    expect(erster.x).toBe(zweiter.x);
    expect(erster.x).toBeCloseTo(neu.karten[0].x + neu.karten[0].breite / 2, 1);
    expect(erster.y).toBeCloseTo(neu.karten[0].y + neu.karten[0].hoehe, 1);
  });
  it('kommt beim Hin und Zurück wieder am selben Platz an', () => {
    const zurueck = umrechnen(umrechnen(inhalt, 'A1', 'QUER'), 'A4', 'QUER');
    expect(zurueck.karten[0].x).toBeCloseTo(100, 0);
    expect(zurueck.schriftPt).toBeCloseTo(10, 1);
  });
  it('passt ein breites Blatt beim Wechsel auf Hoch ein', () => {
    const breit = testInhalt({ format: 'A4', karten: [testKarte('a', 10, 40), testKarte('b', 247, 40)] });
    const hoch = umrechnen(breit, 'A4', 'HOCH');
    const flaeche = zeichenflaeche('A4', 'HOCH');
    for (const k of hoch.karten) {
      expect(k.x).toBeGreaterThanOrEqual(flaeche.x);
      expect(k.x + k.breite).toBeLessThanOrEqual(flaeche.x + flaeche.breite + 0.01);
    }
    expect(hoch.karten[0].breite / hoch.karten[0].hoehe).toBeCloseTo(2, 1);
    expect(hoch.schriftPt).toBeLessThan(10);
  });
  it('gibt denselben Inhalt zurück, wenn sich nichts ändert', () => {
    expect(umrechnen(inhalt, 'A4', 'QUER')).toBe(inhalt);
  });
});

describe('lesbarkeitsHinweis', () => {
  it('nennt das kleinste Format, auf dem die Schrift lesbar ist', () => {
    expect(lesbarkeitsHinweis(testInhalt({ format: 'A4', schriftPt: 5 }))).toBe('Auf A4 schlecht lesbar, nimm A3.');
    expect(lesbarkeitsHinweis(testInhalt({ format: 'A4', schriftPt: 4 }))).toBe('Auf A4 schlecht lesbar, nimm A2.');
  });
  it('schweigt ab 6 pt und rät auf A1 zur größeren Schrift', () => {
    expect(lesbarkeitsHinweis(testInhalt({ schriftPt: 6 }))).toBeNull();
    expect(lesbarkeitsHinweis(testInhalt({ format: 'A1', schriftPt: 5 }))).toBe('Auf A1 schlecht lesbar, stell die Schrift größer.');
  });
});
