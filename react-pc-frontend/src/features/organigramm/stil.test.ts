import { describe, expect, it } from 'vitest';
import { neuOrdnen, vorschlagErstellen } from './anordnen';
import { darunterHinzufuegen, fuegeEin, kopiere, setzeEin, verschiebe } from './bearbeiten';
import { besetzeKarte, karteAusBaustein } from './karten';
import { gemeinsamerStil, gruppeVon, setzeStil, setzeStilDerGruppe, stilFuerNeue } from './stil';
import { testInhalt, testKarte, testVerbindung } from './testDaten';
import type { KartenStil, OrganigrammInhalt } from './typen';
import { haengeUm, setzeVorgesetzten, verbinde } from './verbinden';

const mensch = (id: number, name: string, mehr = {}) => ({ id, name, positionId: null, positionName: null, abteilungen: [], geschaeftsfuehrung: false, ...mehr });
const abteilung = (id: string, stil: KartenStil, y = 60) => testKarte(id, 100, y, { art: 'ABTEILUNG', titel: null, abteilungId: 1, stammName: 'Werkstatt', stil });
const stile = (inhalt: OrganigrammInhalt) => Object.fromEntries(inhalt.karten.map((k) => [k.id, k.stil]));

describe('Die Farbe wechselt nie von selbst', () => {
  const blatt = testInhalt({
    karten: [abteilung('abt', 'HELL'), testKarte('a', 40, 120), testKarte('b', 160, 120, { stil: 'KRAEFTIG' }), testKarte('offen', 220, 120, { art: 'POSITION', offen: true, stil: 'HELL' })],
    verbindungen: [testVerbindung('abt', 'a')],
  });
  const vorher = { abt: 'HELL', a: 'SCHLICHT', b: 'KRAEFTIG', offen: 'HELL' };

  it('beim Verbinden', () => {
    const neu = verbinde(blatt, { von: 'abt', vonSeite: 'UNTEN', nach: 'b', nachSeite: 'OBEN' });
    expect(neu.verbindungen).toHaveLength(2);
    expect(stile(neu)).toEqual(vorher);
  });
  it('beim Umhängen', () => {
    const neu = haengeUm(blatt, 'v-abt-a', { von: 'b', vonSeite: 'UNTEN', nach: 'a', nachSeite: 'OBEN' });
    expect(neu.verbindungen[0].von).toBe('b');
    expect(stile(neu)).toEqual(vorher);
  });
  it('beim Zuordnen und Lösen über „Steht unter“', () => {
    expect(stile(setzeVorgesetzten(blatt, 'b', 'a'))).toEqual(vorher);
    const geloest = setzeVorgesetzten(blatt, 'a', null);
    expect(geloest.verbindungen).toHaveLength(0);
    expect(stile(geloest)).toEqual(vorher);
  });
  it('beim Verschieben und Einrasten', () => {
    expect(stile(verschiebe(blatt, new Set(['a']), 5, 5))).toEqual(vorher);
  });
  it('beim Neuordnen', () => {
    expect(stile(neuOrdnen(blatt))).toEqual(vorher);
  });
  it('beim Besetzen einer offenen Stelle', () => {
    expect(besetzeKarte(blatt.karten[3], mensch(1, 'Max Mustermann'))).toMatchObject({ art: 'MITARBEITER', stil: 'HELL' });
  });
  it('beim Verdoppeln', () => {
    const { inhalt, neueIds } = fuegeEin(blatt, kopiere(blatt, ['b']));
    expect(stile(inhalt)[neueIds[0]]).toBe('KRAEFTIG');
  });
});

describe('Farbe einer neuen Karte', () => {
  it('fängt mit Firmenfarbe für Abteilungen und Weiß für alle anderen an', () => {
    expect(stilFuerNeue([], 'ABTEILUNG')).toBe('KRAEFTIG');
    for (const art of ['MITARBEITER', 'POSITION', 'FREI'] as const) expect(stilFuerNeue([], art)).toBe('SCHLICHT');
  });
  it('folgt der häufigsten Farbe der eigenen Gruppe', () => {
    const karten = [abteilung('x', 'HELL'), testKarte('a', 0, 0, { stil: 'KRAEFTIG' }), testKarte('b', 0, 0, { art: 'POSITION', stil: 'KRAEFTIG' }), testKarte('c', 0, 0)];
    expect(stilFuerNeue(karten, 'MITARBEITER')).toBe('KRAEFTIG');
    expect(stilFuerNeue(karten, 'ABTEILUNG')).toBe('HELL');
  });
  it('nimmt bei Gleichstand die zuletzt hinzugefügte', () => {
    const [a, b] = [testKarte('a', 0, 0, { stil: 'KRAEFTIG' }), testKarte('b', 0, 0, { stil: 'HELL' })];
    expect(stilFuerNeue([a, b], 'FREI')).toBe('HELL');
    expect(stilFuerNeue([b, a], 'FREI')).toBe('KRAEFTIG');
  });
  it('gilt beim Einsetzen und beim Plus', () => {
    const blatt = testInhalt({ karten: [testKarte('a', 60, 60, { stil: 'HELL' })] });
    const { inhalt } = setzeEin(blatt, { art: 'ABTEILUNG', abteilung: { id: 1, name: 'Büro' } }, { x: 200, y: 150 });
    expect(inhalt.karten[1].stil).toBe('KRAEFTIG');
    const plus = darunterHinzufuegen(inhalt, 'a', { art: 'POSITION', position: null });
    expect(stile(plus.inhalt)[plus.id]).toBe('HELL');
  });
});

it('der Vorschlag setzt Leitung und Abteilungen in Firmenfarbe, alle anderen weiß', () => {
  const abteilungen = [{ id: 1, name: 'Werkstatt' }];
  const leute = [mensch(1, 'Max Mustermann', { geschaeftsfuehrung: true }), mensch(2, 'Erika Musterfrau', { abteilungen })];
  const { karten } = vorschlagErstellen({ mitarbeiter: leute, abteilungen, positionen: [] }, 'Muster GmbH', testInhalt());
  expect(karten.map((k) => [k.art, k.stil])).toEqual([['MITARBEITER', 'KRAEFTIG'], ['ABTEILUNG', 'KRAEFTIG'], ['MITARBEITER', 'SCHLICHT']]);
});

describe('Farbe setzen', () => {
  const blatt = testInhalt({ karten: [abteilung('abt', 'KRAEFTIG'), testKarte('a', 0, 0, { gesperrt: true }), testKarte('b', 0, 0, { art: 'POSITION', stil: 'HELL' })] });
  it('ordnet die Karten den beiden Gruppen zu', () => {
    expect(blatt.karten.map(gruppeVon)).toEqual(['ABTEILUNGEN', 'MITARBEITER', 'MITARBEITER']);
  });
  it('färbt die ganze Gruppe um, auch Festgesetzte', () => {
    expect(stile(setzeStilDerGruppe(blatt, 'MITARBEITER', 'KRAEFTIG'))).toEqual({ abt: 'KRAEFTIG', a: 'KRAEFTIG', b: 'KRAEFTIG' });
    expect(stile(setzeStilDerGruppe(blatt, 'ABTEILUNGEN', 'HELL'))).toEqual({ abt: 'HELL', a: 'SCHLICHT', b: 'HELL' });
  });
  it('lässt den Inhalt in Ruhe, wenn die Farbe schon stimmt', () => {
    expect(setzeStil(blatt, ['a'], 'SCHLICHT')).toBe(blatt);
  });
  it('nennt eine gemeinsame Farbe nur, wenn alle sie haben', () => {
    expect(gemeinsamerStil(blatt.karten)).toBeNull();
    expect(gemeinsamerStil([blatt.karten[0]])).toBe('KRAEFTIG');
    expect(gemeinsamerStil([])).toBeNull();
  });
  it('nimmt die Farbe beim Anlegen so, wie sie übergeben wird', () => {
    expect(karteAusBaustein({ art: 'FREI', titel: 'Extern' }, 'k', { x: 0, y: 0, breite: 10, hoehe: 5 }, 'HELL').stil).toBe('HELL');
  });
});
