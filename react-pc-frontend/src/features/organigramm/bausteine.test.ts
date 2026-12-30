import { describe, expect, it } from 'vitest';
import { bausteinListe, betroffeneKarten, findeBaustein, hinweisText, neuzugaenge } from './bausteine';
import { testInhalt, testKarte } from './testDaten';
import type { OrganigrammAenderungen, OrganigrammBausteine } from './typen';

const bausteine: OrganigrammBausteine = {
  mitarbeiter: [
    { id: 1, name: 'Max Mustermann', positionId: null, positionName: 'Werkstattleiter', abteilungen: [], geschaeftsfuehrung: false },
    { id: 2, name: 'Erika Musterfrau', positionId: null, positionName: null, abteilungen: [], geschaeftsfuehrung: false },
  ],
  abteilungen: [{ id: 5, name: 'Montage' }], positionen: [{ id: 7, name: 'Bauleiter' }],
};
const aenderungen: OrganigrammAenderungen = { neueMitarbeiter: [{ id: 2, name: 'Erika Musterfrau' }], ausgeschieden: 1, neueAbteilungen: [], entfallen: 0 };

describe('bausteinListe', () => {
  it('markiert Verwendetes und Neues, Neues steht vorn', () => {
    const [, , leute, abteilungen] = bausteinListe(bausteine, testInhalt({ karten: [testKarte('k', 0, 0, { art: 'MITARBEITER', mitarbeiterId: 1 })] }), aenderungen, '');
    expect(leute.eintraege.map((e) => [e.name, e.verwendet, e.neu])).toEqual([['Erika Musterfrau', false, true], ['Max Mustermann', true, false]]);
    expect(abteilungen.titel).toBe('Abteilungen');
  });
  it('sucht in Name und Position und lässt leere Abschnitte weg', () => {
    const treffer = bausteinListe(bausteine, testInhalt(), null, 'werkstatt');
    expect(treffer.map((a) => a.titel)).toEqual(['Mitarbeiter']);
    expect(treffer[0].eintraege.map((e) => e.name)).toEqual(['Max Mustermann']);
  });
});

describe('findeBaustein', () => {
  it('findet auch Positionen, die nur die Suche zeigt', () => {
    expect(bausteinListe(bausteine, testInhalt(), null, '')[0].eintraege).toHaveLength(1);
    expect(findeBaustein(bausteine, 'p-7')?.name).toBe('Bauleiter');
    expect(findeBaustein(bausteine, 'm-99')).toBeUndefined();
  });
});

describe('Hinweis auf Änderungen', () => {
  it('zählt in einfachen Worten auf', () => {
    expect(hinweisText(aenderungen)).toBe('Seit dem letzten Speichern: 1 neuer Mitarbeiter, 1 Stelle unbesetzt');
    expect(hinweisText({ neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [{ id: 1, name: 'x' }, { id: 2, name: 'y' }], entfallen: 2 }))
      .toBe('Seit dem letzten Speichern: 2 neue Abteilungen, 2 Karten ohne Abteilung oder Position');
    expect(hinweisText({ neueMitarbeiter: [], ausgeschieden: 0, neueAbteilungen: [], entfallen: 0 })).toBeNull();
  });
  it('findet Betroffene auf dem Blatt', () => {
    const inhalt = testInhalt({ karten: [testKarte('a', 0, 0, { art: 'MITARBEITER', offen: true }), testKarte('b', 0, 0, { stammFehlt: true }), testKarte('c', 0, 0, { art: 'POSITION', offen: true })] });
    expect(betroffeneKarten(inhalt)).toEqual(['a', 'b']);
  });
  it('blendet schon eingesetzte Neuzugänge aus', () => {
    const inhalt = testInhalt({ karten: [testKarte('k', 0, 0, { art: 'MITARBEITER', mitarbeiterId: 2 })] });
    expect(neuzugaenge(aenderungen, inhalt).neueMitarbeiter).toEqual([]);
  });
});
