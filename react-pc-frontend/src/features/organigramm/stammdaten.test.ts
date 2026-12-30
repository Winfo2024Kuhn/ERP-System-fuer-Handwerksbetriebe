import { describe, expect, it } from 'vitest';
import { bekannteIds, mitStammdaten } from './stammdaten';
import { testInhalt, testKarte } from './testDaten';
import type { OrganigrammBausteine } from './typen';

const bausteine: OrganigrammBausteine = {
  mitarbeiter: [{ id: 1, name: 'Max Mustermann', positionId: 7, positionName: 'Meister', abteilungen: [{ id: 2, name: 'Werkstatt' }, { id: 3, name: 'Büro' }], geschaeftsfuehrung: false }],
  abteilungen: [{ id: 2, name: 'Werkstatt' }],
  positionen: [{ id: 7, name: 'Meister' }, { id: 8, name: 'Bauleiter' }],
};
const mensch = { art: 'MITARBEITER' as const, titel: null, mitarbeiterId: 1 };
const eine = (mehr: Parameters<typeof testKarte>[3]) => mitStammdaten(testInhalt({ karten: [testKarte('a', 0, 0, mehr)] }), bausteine).karten[0];

describe('mitStammdaten', () => {
  it('zieht Namen, Position und Abteilung nach', () => {
    expect(eine({ ...mensch, stammName: 'Max Alt' })).toMatchObject({ stammName: 'Max Mustermann', stammRolle: 'Meister', stammAbteilung: 'Werkstatt, Büro', offen: false });
    expect(eine({ ...mensch, positionId: 8 })).toMatchObject({ stammRolle: 'Bauleiter' });
    expect(eine({ art: 'ABTEILUNG', titel: 'Halle', abteilungId: 2, stammName: 'Alt' })).toMatchObject({ stammName: 'Werkstatt', titel: 'Halle', stammFehlt: false });
    expect(eine({ art: 'POSITION', titel: null, positionId: 8, offen: true })).toMatchObject({ stammRolle: 'Bauleiter', offen: true });
  });
  it('macht die Stelle eines Ausgeschiedenen offen und behält die Rolle', () => {
    expect(eine({ ...mensch, mitarbeiterId: 9, stammName: 'Erika Musterfrau', stammRolle: 'Monteurin' })).toMatchObject({ offen: true, stammName: null, stammRolle: 'Monteurin' });
    expect(eine({ ...mensch, offen: true })).toMatchObject({ offen: false, stammName: 'Max Mustermann' });
  });
  it('kennzeichnet gelöschte Abteilungen und Positionen und behält den letzten Namen', () => {
    expect(eine({ art: 'ABTEILUNG', titel: null, abteilungId: 9, stammName: 'Lager' })).toMatchObject({ stammFehlt: true, stammName: 'Lager' });
    expect(eine({ ...mensch, positionId: 99, stammRolle: 'Polier' })).toMatchObject({ stammFehlt: true, stammRolle: 'Polier' });
  });
  it('gibt denselben Inhalt zurück, wenn alles aktuell ist', () => {
    const inhalt = testInhalt({ karten: [testKarte('a', 0, 0), testKarte('b', 0, 0, { ...mensch, stammName: 'Max Mustermann', stammRolle: 'Meister', stammAbteilung: 'Werkstatt, Büro' })] });
    expect(mitStammdaten(inhalt, bausteine)).toBe(inhalt);
  });
});

it('bekannteIds nennt alle angezeigten Mitarbeiter und Abteilungen', () => {
  expect(bekannteIds(bausteine)).toEqual({ mitarbeiterIds: [1], abteilungIds: [2] });
});
