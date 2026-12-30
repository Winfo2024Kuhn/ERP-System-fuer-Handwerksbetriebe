import { describe, expect, it } from 'vitest';
import { fangbereichMm, rasteEin, rasteGroesseEin } from './einrasten';

const flaeche = { x: 10, y: 28, breite: 277, hoehe: 168 };
const basis = { flaeche, blattMitteX: 148.5, raster: null, fang: 2 };

describe('fangbereichMm', () => {
  it('ist am Bildschirm immer gleich groß, egal wie weit hineingezoomt ist', () => {
    expect(fangbereichMm(2) * 2).toBeCloseTo(fangbereichMm(0.5) * 0.5);
  });
});

describe('rasteEin', () => {
  const andere = [{ x: 100, y: 50, breite: 40, hoehe: 20 }];
  it('zieht an die Kante einer anderen Karte und zeigt die Hilfslinie', () => {
    const e = rasteEin({ x: 101.5, y: 120, breite: 40, hoehe: 20 }, andere, basis);
    expect(e.dx).toBeCloseTo(-1.5);
    expect(e.dy).toBe(0);
    expect(e.hilfslinien.some((l) => l.art === 'AUSRICHTUNG' && l.x1 === 100 && l.x2 === 100)).toBe(true);
  });
  it('richtet Mitte an Mitte aus, auch bei anderer Breite', () => {
    const e = rasteEin({ x: 109, y: 120, breite: 20, hoehe: 20 }, andere, basis);
    expect(e.dx).toBeCloseTo(1);
  });
  it('bleibt außerhalb des Fangbereichs frei', () => {
    expect(rasteEin({ x: 172, y: 120, breite: 30, hoehe: 20 }, andere, basis)).toMatchObject({ dx: 0, dy: 0, hilfslinien: [] });
  });
  it('rastet auf der Blattmitte ein', () => {
    const e = rasteEin({ x: 128, y: 120, breite: 40, hoehe: 20 }, [], basis);
    expect(128 + e.dx + 20).toBeCloseTo(148.5);
  });
  it('hält gleiche Abstände in einer Reihe', () => {
    const reihe = [{ x: 20, y: 50, breite: 40, hoehe: 20 }, { x: 70, y: 50, breite: 40, hoehe: 20 }];
    const e = rasteEin({ x: 121, y: 53, breite: 33, hoehe: 14 }, reihe, basis);
    expect(121 + e.dx).toBeCloseTo(120);
    expect(e.hilfslinien.filter((l) => l.art === 'ABSTAND')).toHaveLength(2);
  });
  it('nimmt das Raster erst, wenn keine Karte in der Nähe ist', () => {
    const e = rasteEin({ x: 201.2, y: 121.4, breite: 33, hoehe: 14 }, [], { ...basis, raster: 5, fang: 1.5 });
    expect(201.2 + e.dx).toBeCloseTo(200);
    expect(121.4 + e.dy).toBeCloseTo(120);
    expect(e.hilfslinien).toEqual([]);
  });
});

describe('rasteGroesseEin', () => {
  it('zieht nur die bewegte Kante', () => {
    const e = rasteGroesseEin({ x: 100, y: 100, breite: 39, hoehe: 20 }, { rechts: true }, [{ x: 100, y: 50, breite: 40, hoehe: 20 }], basis);
    expect(e.rechteck).toEqual({ x: 100, y: 100, breite: 40, hoehe: 20 });
    expect(e.hilfslinien).toHaveLength(1);
  });
  it('lässt beim Ziehen links die rechte Kante stehen', () => {
    const e = rasteGroesseEin({ x: 101, y: 100, breite: 59, hoehe: 20 }, { links: true }, [{ x: 100, y: 50, breite: 40, hoehe: 20 }], basis);
    expect(e.rechteck.x + e.rechteck.breite).toBeCloseTo(160);
    expect(e.rechteck.x).toBeCloseTo(100);
  });
});
