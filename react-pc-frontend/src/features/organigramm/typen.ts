/** Datenmodell des Organigramms nach docs/organigramm-api.md. Alle Maße in Millimetern auf dem Blatt. */

export type BlattFormat = 'A4' | 'A3' | 'A2' | 'A1';
export type BlattAusrichtung = 'QUER' | 'HOCH';
export type KartenArt = 'MITARBEITER' | 'ABTEILUNG' | 'POSITION' | 'FREI';
export type KartenStil = 'KRAEFTIG' | 'HELL' | 'SCHLICHT';
export type KartenSeite = 'OBEN' | 'RECHTS' | 'UNTEN' | 'LINKS';
export type LinienArt = 'DURCHGEZOGEN' | 'GESTRICHELT';

export interface Punkt {
  x: number;
  y: number;
}

export interface Rechteck extends Punkt {
  breite: number;
  hoehe: number;
}

/** Das, was gespeichert wird. */
export interface KarteGespeichert extends Rechteck {
  id: string;
  art: KartenArt;
  mitarbeiterId: number | null;
  abteilungId: number | null;
  positionId: number | null;
  /** Eigener Name nur im Organigramm; null = Name aus den Stammdaten. */
  titel: string | null;
  /** Eigene Rolle nur im Organigramm; null = Position aus den Stammdaten. */
  rolle: string | null;
  gesperrt: boolean;
  stil: KartenStil;
}

/** Karte, wie sie der Server liefert und wie der Editor sie hält. */
export interface Karte extends KarteGespeichert {
  stammName: string | null;
  stammRolle: string | null;
  stammAbteilung: string | null;
  offen: boolean;
  stammFehlt: boolean;
}

export interface Verbindung {
  id: string;
  /** Übergeordnete Karte. */
  von: string;
  nach: string;
  vonSeite: KartenSeite;
  nachSeite: KartenSeite;
  linie: LinienArt;
  punkte: Punkt[];
}

export interface OrganigrammInhalt<K extends KarteGespeichert = Karte> {
  format: BlattFormat;
  ausrichtung: BlattAusrichtung;
  titel: string;
  schriftPt: number;
  karten: K[];
  verbindungen: Verbindung[];
}

export interface OrganigrammFirma {
  name: string;
  farbe: string;
  logoVorhanden: boolean;
}

export interface NameMitId {
  id: number;
  name: string;
}

export interface OrganigrammAenderungen {
  neueMitarbeiter: NameMitId[];
  ausgeschieden: number;
  neueAbteilungen: NameMitId[];
  entfallen: number;
}

export interface Organigramm {
  vorhanden: boolean;
  version: number;
  geaendertAm: string | null;
  geaendertVon: string | null;
  inhalt: OrganigrammInhalt | null;
  firma: OrganigrammFirma;
  aenderungen: OrganigrammAenderungen;
}

export interface BausteinMitarbeiter extends NameMitId {
  positionId: number | null;
  positionName: string | null;
  abteilungen: NameMitId[];
  geschaeftsfuehrung: boolean;
}

export interface OrganigrammBausteine {
  mitarbeiter: BausteinMitarbeiter[];
  abteilungen: NameMitId[];
  positionen: NameMitId[];
}

/** Mitarbeiter und Abteilungen, die beim Speichern im Editor zu sehen waren. */
export interface BekannteIds {
  mitarbeiterIds: number[];
  abteilungIds: number[];
}

export interface OrganigrammStandZeile {
  id: number;
  nummer: number;
  erstelltAm: string;
  erstelltVon: string | null;
  notiz: string | null;
  anzahlKarten: number;
  format: BlattFormat;
  ausrichtung: BlattAusrichtung;
}

export interface OrganigrammStand extends OrganigrammStandZeile {
  inhalt: OrganigrammInhalt;
}
