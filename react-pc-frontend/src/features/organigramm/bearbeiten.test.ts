import { describe, expect, it } from 'vitest';
import {
  bewegteKarten, darunterHinzufuegen, fuegeEin, kopiere, loesche, richteAus, setzeEin, setzeGroesseAlle, setzeLage, verschiebe, verteile,
} from './bearbeiten';
import { zeichenflaeche } from './blatt';
import { testInhalt, testKarte, testVerbindung } from './testDaten';

const baum = testInhalt({
  karten: [testKarte('chef', 100, 60), testKarte('a', 60, 100), testKarte('b', 140, 100, { gesperrt: true }), testKarte('c', 140, 140)],
  verbindungen: [testVerbindung('chef', 'a'), testVerbindung('chef', 'b'), testVerbindung('b', 'c')],
});
const karte = (inhalt: typeof baum, id: string) => inhalt.karten.find((k) => k.id === id)!;

describe('verschieben', () => {
  it('nimmt Untergebene mit, Festgesetzte und alles unter ihnen bleiben stehen', () => {
    expect([...bewegteKarten(baum, ['chef'], true)].sort()).toEqual(['a', 'chef']);
    expect([...bewegteKarten(baum, ['chef'], false)]).toEqual(['chef']);
    expect(bewegteKarten(baum, ['b'], true).size).toBe(0);
  });
  it('hält die Gruppe als Ganzes auf dem Blatt', () => {
    const neu = verschiebe(baum, new Set(['chef', 'a']), -500, 0);
    const fl = zeichenflaeche('A3', 'QUER');
    expect(karte(neu, 'a').x).toBeCloseTo(fl.x, 1);
    expect(karte(neu, 'chef').x - karte(neu, 'a').x).toBeCloseTo(40, 1);
  });
  it('zieht die Linien nach', () => {
    const neu = verschiebe(baum, new Set(['a']), 0, 10);
    const punkte = neu.verbindungen[0].punkte;
    expect(punkte[punkte.length - 1]).toEqual({ x: 80, y: 110 });
  });
});

describe('Größe', () => {
  it('lässt Festgesetzte unberührt', () => {
    expect(setzeLage(baum, 'b', { x: 0, y: 0, breite: 10, hoehe: 10 })).toBe(baum);
    const neu = setzeGroesseAlle(baum, { breite: 60 });
    expect(karte(neu, 'a')).toMatchObject({ breite: 60, x: 50, hoehe: 20 });
    expect(karte(neu, 'b').breite).toBe(40);
  });
});

describe('löschen', () => {
  it('nimmt die Linien der Karte mit, aber keine festgesetzte Karte', () => {
    const neu = loesche(baum, ['a', 'b'], []);
    expect(neu.karten.map((k) => k.id)).toEqual(['chef', 'b', 'c']);
    expect(neu.verbindungen.map((v) => v.id)).toEqual(['v-chef-b', 'v-b-c']);
  });
});

describe('kopieren und einfügen', () => {
  it('legt neue Karten samt Linien untereinander an, frei beweglich', () => {
    const { inhalt, neueIds } = fuegeEin(baum, kopiere(baum, ['b', 'c']));
    expect(neueIds).toHaveLength(2);
    expect(inhalt.karten).toHaveLength(6);
    expect(new Set(inhalt.karten.map((k) => k.id)).size).toBe(6);
    expect(inhalt.verbindungen).toHaveLength(4);
    expect(inhalt.karten.slice(-2).every((k) => !k.gesperrt)).toBe(true);
  });
});

describe('ausrichten und verteilen', () => {
  const reihe = testInhalt({ karten: [testKarte('a', 50, 60), testKarte('b', 100, 65), testKarte('c', 200, 70)] });
  it('richtet an der Oberkante aus', () => {
    expect(richteAus(reihe, ['a', 'b', 'c'], 'OBEN').karten.map((k) => k.y)).toEqual([60, 60, 60]);
  });
  it('verteilt mit gleichen Abständen', () => {
    expect(verteile(reihe, ['a', 'b', 'c'], 'WAAGERECHT').karten.map((k) => k.x)).toEqual([50, 125, 200]);
  });
});

describe('einsetzen', () => {
  it('sucht einen freien Platz', () => {
    const { inhalt, id } = setzeEin(baum, { art: 'FREI', titel: 'Extern' }, { x: 120, y: 70 });
    const neu = karte(inhalt, id);
    for (const k of baum.karten) {
      const frei = neu.x >= k.x + k.breite || k.x >= neu.x + neu.breite || neu.y >= k.y + k.hoehe || k.y >= neu.y + neu.hoehe;
      expect(frei).toBe(true);
    }
  });
  it('hängt mit dem Plus eine verbundene Karte darunter, neben die Geschwister', () => {
    const { inhalt, id } = darunterHinzufuegen(baum, 'chef', { art: 'POSITION', position: null });
    const neu = karte(inhalt, id);
    expect(neu.y).toBeGreaterThan(karte(inhalt, 'chef').y);
    expect(inhalt.verbindungen.at(-1)).toMatchObject({ von: 'chef', nach: id });
  });
});
