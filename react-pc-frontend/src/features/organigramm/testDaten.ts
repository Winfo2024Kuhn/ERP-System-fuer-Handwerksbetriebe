import type { Karte, OrganigrammInhalt, Verbindung } from './typen';

/** Dummy-Karten für Tests. Nie echte Namen verwenden. */
export function testKarte(id: string, x: number, y: number, mehr: Partial<Karte> = {}): Karte {
  return {
    id, art: 'FREI', mitarbeiterId: null, abteilungId: null, positionId: null,
    titel: `Karte ${id}`, rolle: null, x, y, breite: 40, hoehe: 20, gesperrt: false, stil: 'SCHLICHT',
    stammName: null, stammRolle: null, stammAbteilung: null, offen: false, stammFehlt: false,
    ...mehr,
  };
}

export function testVerbindung(von: string, nach: string, mehr: Partial<Verbindung> = {}): Verbindung {
  return {
    id: `v-${von}-${nach}`, von, nach, vonSeite: 'UNTEN', nachSeite: 'OBEN', linie: 'DURCHGEZOGEN', punkte: [],
    ...mehr,
  };
}

export function testInhalt(mehr: Partial<OrganigrammInhalt> = {}): OrganigrammInhalt {
  return { format: 'A3', ausrichtung: 'QUER', titel: 'Organigramm', schriftPt: 10, karten: [], verbindungen: [], ...mehr };
}
