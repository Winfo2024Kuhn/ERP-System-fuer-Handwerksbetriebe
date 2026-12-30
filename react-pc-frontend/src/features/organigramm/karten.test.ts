import { describe, expect, it } from 'vitest';
import {
  anzeigeName, anzeigeRolle, besetzeKarte, istUnbesetzt, karteAusBaustein, neueKartenId, setzeRolle, zumSpeichern,
} from './karten';
import { testInhalt, testKarte } from './testDaten';
import type { OrganigrammBausteine } from './typen';

const bausteine: OrganigrammBausteine = {
  mitarbeiter: [{ id: 1, name: 'Max Mustermann', positionId: 7, positionName: 'Werkstattleiter', abteilungen: [{ id: 2, name: 'Werkstatt' }], geschaeftsfuehrung: false }],
  abteilungen: [{ id: 2, name: 'Werkstatt' }],
  positionen: [{ id: 7, name: 'Werkstattleiter' }, { id: 8, name: 'Bauleiter' }],
};

describe('Anzeige einer Karte', () => {
  it('nimmt den eigenen Namen vor den Stammdaten', () => {
    expect(anzeigeName(testKarte('a', 0, 0, { titel: null, stammName: 'Max Mustermann' }))).toBe('Max Mustermann');
    expect(anzeigeName(testKarte('a', 0, 0, { titel: 'Max', stammName: 'Max Mustermann' }))).toBe('Max');
  });
  it('zeigt bei Ausgeschiedenen immer „Position offen“, die Rolle bleibt', () => {
    const karte = testKarte('a', 0, 0, { titel: 'Max', offen: true, stammRolle: 'Bauleiter' });
    expect(anzeigeName(karte)).toBe('Position offen');
    expect(anzeigeRolle(karte)).toBe('Bauleiter');
    expect(istUnbesetzt(karte)).toBe(true);
    expect(istUnbesetzt(testKarte('b', 0, 0, { art: 'POSITION' }))).toBe(true);
  });
});

describe('Karten anlegen', () => {
  const lage = { x: 1, y: 2, breite: 52, hoehe: 20 };
  it('übernimmt Name und Position des Mitarbeiters als Verknüpfung', () => {
    const k = karteAusBaustein({ art: 'MITARBEITER', mitarbeiter: bausteine.mitarbeiter[0] }, 'k-1', lage);
    expect(k).toMatchObject({ mitarbeiterId: 1, titel: null, rolle: null, stammName: 'Max Mustermann', stammRolle: 'Werkstattleiter', stammAbteilung: 'Werkstatt', offen: false });
  });
  it('gibt einer offenen Stelle immer eine Rolle', () => {
    expect(karteAusBaustein({ art: 'POSITION', position: null }, 'k', lage)).toMatchObject({ positionId: null, rolle: 'Neue Stelle', offen: true });
    expect(karteAusBaustein({ art: 'POSITION', position: bausteine.positionen[1] }, 'k', lage)).toMatchObject({ positionId: 8, rolle: null, stammRolle: 'Bauleiter' });
  });
  it('vergibt freie Nummern', () => {
    expect(neueKartenId([])).toBe('k-1');
    expect(neueKartenId([testKarte('k-3', 0, 0), testKarte('andere', 0, 0)])).toBe('k-4');
  });
});

describe('besetzeKarte', () => {
  it('lässt Platz und Rolle der offenen Stelle stehen', () => {
    const stelle = testKarte('k-1', 5, 6, { art: 'POSITION', titel: null, positionId: 8, stammRolle: 'Bauleiter', offen: true });
    const besetzt = besetzeKarte(stelle, bausteine.mitarbeiter[0]);
    expect(besetzt).toMatchObject({ id: 'k-1', x: 5, art: 'MITARBEITER', mitarbeiterId: 1, positionId: 8, stammRolle: 'Bauleiter', stammName: 'Max Mustermann', offen: false });
  });
  it('schreibt die Rolle des Vorgängers fest, wenn sie nur an ihm hing', () => {
    const karte = testKarte('k', 0, 0, { art: 'MITARBEITER', mitarbeiterId: 9, titel: 'Alt', stammRolle: 'Bauleiter', offen: true });
    expect(besetzeKarte(karte, bausteine.mitarbeiter[0])).toMatchObject({ titel: null, rolle: 'Bauleiter' });
  });
});

describe('setzeRolle', () => {
  const karte = karteAusBaustein({ art: 'MITARBEITER', mitarbeiter: bausteine.mitarbeiter[0] }, 'k', { x: 0, y: 0, breite: 52, hoehe: 20 });
  it('wählt eine Position, freien Text oder die Stammdaten', () => {
    expect(setzeRolle(karte, { positionId: 8 }, bausteine)).toMatchObject({ positionId: 8, rolle: null, stammRolle: 'Bauleiter' });
    expect(setzeRolle(karte, { text: 'Vertretung' }, bausteine)).toMatchObject({ rolle: 'Vertretung' });
    const zurueck = setzeRolle({ ...karte, positionId: 8, rolle: 'x', stammRolle: 'Bauleiter' }, { stammdaten: true }, bausteine);
    expect(zurueck).toMatchObject({ positionId: null, rolle: null, stammRolle: 'Werkstattleiter' });
  });
  it('lässt eine offene Stelle nie ohne Rolle', () => {
    const stelle = karteAusBaustein({ art: 'POSITION', position: null }, 'k', { x: 0, y: 0, breite: 52, hoehe: 20 });
    expect(setzeRolle(stelle, { text: '  ' }, bausteine)).toMatchObject({ rolle: 'Neue Stelle' });
  });
});

describe('zumSpeichern', () => {
  it('schickt nur die Felder des Vertrags', () => {
    const daten = zumSpeichern(testInhalt({ karten: [testKarte('a', 1, 2, { stammName: 'Max Mustermann' })] }));
    expect(Object.keys(daten.karten[0]).sort()).toEqual([
      'abteilungId', 'art', 'breite', 'gesperrt', 'hoehe', 'id', 'mitarbeiterId', 'positionId', 'rolle', 'stil', 'titel', 'x', 'y',
    ]);
  });
});
