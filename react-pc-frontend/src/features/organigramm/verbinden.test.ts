import { describe, expect, it } from 'vitest';
import { haengeUm, setzeVorgesetzten, verbinde, verbindungErlaubt } from './verbinden';
import { testInhalt, testKarte, testVerbindung } from './testDaten';

const inhalt = testInhalt({
  karten: [testKarte('a', 100, 60), testKarte('b', 100, 120), testKarte('c', 200, 120)],
  verbindungen: [testVerbindung('a', 'b')],
});

describe('verbinde', () => {
  it('lässt weder sich selbst noch Doppeltes zu, auch nicht andersherum', () => {
    expect(verbindungErlaubt(inhalt, 'a', 'a')).toBe(false);
    expect(verbindungErlaubt(inhalt, 'a', 'b')).toBe(false);
    expect(verbindungErlaubt(inhalt, 'b', 'a')).toBe(false);
    expect(verbindungErlaubt(inhalt, 'a', 'c')).toBe(true);
    expect(verbinde(inhalt, { von: 'a', vonSeite: 'UNTEN', nach: 'b', nachSeite: 'OBEN' })).toBe(inhalt);
  });
  it('legt die Linie mit fertigem Verlauf an', () => {
    const neu = verbinde(inhalt, { von: 'a', vonSeite: 'UNTEN', nach: 'c', nachSeite: null });
    expect(neu.verbindungen[1]).toMatchObject({ von: 'a', nach: 'c', nachSeite: 'OBEN', linie: 'DURCHGEZOGEN' });
    expect(neu.verbindungen[1].punkte.length).toBeGreaterThan(1);
  });
  it('macht die obere Karte zur übergeordneten, wenn von unten nach oben gezogen wird', () => {
    const neu = verbinde(inhalt, { von: 'c', vonSeite: 'OBEN', nach: 'a', nachSeite: 'UNTEN' });
    expect(neu.verbindungen[1]).toMatchObject({ von: 'a', vonSeite: 'UNTEN', nach: 'c', nachSeite: 'OBEN' });
  });
});

describe('haengeUm', () => {
  it('setzt ein Ende auf eine andere Karte', () => {
    const neu = haengeUm(inhalt, 'v-a-b', { von: 'a', vonSeite: 'UNTEN', nach: 'c', nachSeite: 'LINKS' });
    expect(neu.verbindungen).toHaveLength(1);
    expect(neu.verbindungen[0]).toMatchObject({ id: 'v-a-b', nach: 'c', nachSeite: 'LINKS' });
  });
  it('lehnt eine doppelte Linie ab', () => {
    const zwei = verbinde(inhalt, { von: 'a', vonSeite: 'UNTEN', nach: 'c', nachSeite: 'OBEN' });
    expect(haengeUm(zwei, 'v-a-b', { von: 'a', vonSeite: 'UNTEN', nach: 'c', nachSeite: 'OBEN' })).toBe(zwei);
  });
});

describe('setzeVorgesetzten', () => {
  it('ersetzt oder löst die Linie nach oben', () => {
    const um = setzeVorgesetzten(inhalt, 'b', 'c');
    expect(um.verbindungen).toHaveLength(1);
    expect(um.verbindungen[0]).toMatchObject({ von: 'c', nach: 'b' });
    expect(setzeVorgesetzten(inhalt, 'b', null).verbindungen).toEqual([]);
  });
});
