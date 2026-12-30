import { describe, expect, it } from 'vitest';
import { anker, besteSeiten, linienNachziehen, linienZug } from './linien';
import { testKarte, testVerbindung } from './testDaten';
import type { KartenSeite, Punkt, Rechteck, Verbindung } from './typen';

function rechtwinklig(punkte: Punkt[]): boolean {
  return punkte.every((p, i) => i === 0 || p.x === punkte[i - 1].x || p.y === punkte[i - 1].y);
}
function kreuztInneres(punkte: Punkt[], r: Rechteck): boolean {
  return punkte.some((p, i) => {
    if (i === 0) return false;
    const q = punkte[i - 1];
    const links = Math.min(p.x, q.x), rechts = Math.max(p.x, q.x), oben = Math.min(p.y, q.y), unten = Math.max(p.y, q.y);
    return links < r.x + r.breite - 0.5 && rechts > r.x + 0.5 && oben < r.y + r.hoehe - 0.5 && unten > r.y + 0.5;
  });
}

describe('linienZug', () => {
  const a = { x: 100, y: 50, breite: 40, hoehe: 20 };
  it('zieht senkrecht untereinander eine gerade Linie', () => {
    expect(linienZug(a, 'UNTEN', { x: 100, y: 100, breite: 40, hoehe: 20 }, 'OBEN', 4)).toEqual([{ x: 120, y: 70 }, { x: 120, y: 100 }]);
  });
  it('knickt in der Mitte, wenn das Ziel versetzt liegt', () => {
    expect(linienZug(a, 'UNTEN', { x: 200, y: 100, breite: 40, hoehe: 20 }, 'OBEN', 4)).toEqual([
      { x: 120, y: 70 }, { x: 120, y: 85 }, { x: 220, y: 85 }, { x: 220, y: 100 },
    ]);
  });
  it('bleibt bei jeder Lage und jeder Seite rechtwinklig, im Limit und außerhalb beider Karten', () => {
    const seiten: KartenSeite[] = ['OBEN', 'RECHTS', 'UNTEN', 'LINKS'];
    for (const vs of seiten) for (const ns of seiten) {
      for (const [x, y] of [[200, 100], [200, 50], [200, 0], [100, 120], [100, 0], [0, 50], [0, 0], [0, 120], [150, 78]]) {
        const b = { x, y, breite: 40, hoehe: 20 };
        const zug = linienZug(a, vs, b, ns, 4);
        const name = `${vs}→${ns} ${x}/${y}`;
        expect(rechtwinklig(zug), name).toBe(true);
        expect(zug.length, name).toBeGreaterThanOrEqual(2);
        expect(zug.length, name).toBeLessThanOrEqual(8);
        expect(zug[0], name).toEqual(anker(a, vs));
        expect(zug[zug.length - 1], name).toEqual(anker(b, ns));
        expect(kreuztInneres(zug, a), name).toBe(false);
        expect(kreuztInneres(zug, b), name).toBe(false);
      }
    }
  });
});

describe('linienNachziehen', () => {
  const chef = testKarte('chef', 100, 40);
  const karten = [chef, testKarte('a', 20, 100), testKarte('b', 180, 120)];
  const linien = [testVerbindung('chef', 'a'), testVerbindung('chef', 'b')];
  it('gibt Geschwistern einen gemeinsamen Querbalken', () => {
    const [a, b] = linienNachziehen(karten, linien, 1);
    expect(a.punkte[1].y).toBe(80);
    expect(b.punkte[1].y).toBe(80);
  });
  it('führt untereinander stehende Karten an einer gemeinsamen Schiene', () => {
    const stapel = [chef, testKarte('a', 100, 70), testKarte('b', 100, 95)];
    const v = [testVerbindung('chef', 'a', { vonSeite: 'LINKS', nachSeite: 'LINKS' }), testVerbindung('chef', 'b', { vonSeite: 'LINKS', nachSeite: 'LINKS' })];
    const [a, b] = linienNachziehen(stapel, v, 1);
    expect(a.punkte[1].x).toBe(96);
    expect(b.punkte[1].x).toBe(96);
  });
  it('rechnet nur Linien neu, die an bewegten Karten oder deren Geschwistern hängen', () => {
    const mehr = [...karten, testKarte('x', 300, 40), testKarte('y', 300, 100)];
    const alle = linienNachziehen(mehr, [...linien, testVerbindung('x', 'y')], 1);
    const verschoben = mehr.map((k) => (k.id === 'a' ? { ...k, x: 30 } : k));
    const neu = linienNachziehen(verschoben, alle, 1, new Set(['a']));
    expect(neu[0]).not.toBe(alle[0]);
    expect(neu[2]).toBe(alle[2]);
  });
  it('behält dieselbe Liste, wenn nichts betroffen ist', () => {
    const alle: Verbindung[] = linienNachziehen(karten, linien, 1);
    expect(linienNachziehen(karten, alle, 1, new Set(['fremd']))).toBe(alle);
  });
});

describe('besteSeiten', () => {
  const a = { x: 100, y: 100, breite: 40, hoehe: 20 };
  it('wählt die zugewandten Seiten', () => {
    expect(besteSeiten(a, { ...a, y: 160 })).toEqual(['UNTEN', 'OBEN']);
    expect(besteSeiten(a, { ...a, x: 200 })).toEqual(['RECHTS', 'LINKS']);
    expect(besteSeiten(a, { ...a, y: 20 })).toEqual(['OBEN', 'UNTEN']);
  });
});
