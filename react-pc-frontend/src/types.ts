import type { Bauleistung, Steuerart, SteuerartVorschlagGrund } from './lib/umsatzsteuer';
import type { KundenArt } from './lib/kundenSteuerAngaben';
import type { KundenSkonto } from './lib/skonto';
import type { SkontoZusage } from './lib/skontoZusage';

export interface Kunde extends KundenSkonto {
  id: string | number;
  name: string;
  kundenart?: KundenArt;
  ustIdNr?: string | null;
  leitwegId?: string | null;
  ansprechpartner?: string;
  kundennummer?: string;
  anrede?: string;
  /** Anrede des Hauptansprechpartners, ohne ihn die des Kunden. */
  anredeAnschreiben?: string | null;
  /** Name des Hauptansprechpartners. */
  ansprechspartner?: string;
  strasse?: string;
  plz?: string;
  ort?: string;
  zahlungsziel?: number;
  kundenEmails?: string[];
}

export interface KundeStatistik {
  projektAnzahl: number;
  anfrageAnzahl: number;
  emailAdresseAnzahl: number;
  letzteAktivitaet?: string;
  /** Brutto. */
  gesamtUmsatz?: number;
  /** Summe der Nachkalkulationen aller Projekte, netto gerechnet. */
  gesamtErgebnis?: number;
}

/** Schlanke Projekt-Karte für die Kunden-Detailseite (Backend: KundeProjektKurzDto). */
export interface KundeProjektKurz {
  id: number;
  bauvorhaben?: string;
  auftragsnummer?: string;
  anlegedatum?: string;
  abschlussdatum?: string;
  bezahlt: boolean;
  bruttoPreis?: number;
}

/** Schlanke Anfrage-Karte für die Kunden-Detailseite (Backend: KundeAnfrageKurzDto). */
export interface KundeAnfrageKurz {
  id: number;
  bauvorhaben?: string;
  /** Eigene Nummer der Anfrage; null, wenn der Betrieb für Anfragen keine Nummern vergibt. */
  anfragenummer?: string | null;
  /** Nummer des Angebots zur Anfrage (nicht die eigene Nummer der Anfrage). */
  anfragesnummer?: string;
  anlegedatum?: string;
  betrag?: number;
}

export interface KundeNotiz {
  id: number;
  text: string;
  erstelltAm: string;
}

export interface KundeDetail extends KundenSkonto {
  id: number;
  kundennummer: string;
  name: string;
  /** Privatkunde, Firma oder öffentlicher Auftraggeber; der Server liefert nie null. */
  kundenart?: KundenArt;
  /** USt-IdNr. des Kunden (normalisiert, z. B. „DE123456789“), freiwillig, nicht bei Privatkunden. */
  ustIdNr?: string | null;
  /** Leitweg-ID (Käuferreferenz der E-Rechnung), nur bei öffentlichen Auftraggebern. */
  leitwegId?: string | null;
  anrede?: string;
  /** Name des Hauptansprechpartners, vom Server abgeleitet; wird nie mitgeschickt. */
  ansprechspartner?: string;
  /** Zahl der Ansprechpartner für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  ansprechpartnerAnzahl?: number;
  /** Anrede fürs Anschreiben: die des Hauptansprechpartners, ohne ihn die des Kunden. */
  anredeAnschreiben?: string | null;
  /** Geburtstag des Kunden selbst (`YYYY-MM-DD`), freiwillig; der Kalender zeigt ihn ohne Alter. */
  geburtstag?: string | null;
  strasse?: string;
  plz?: string;
  ort?: string;
  telefon?: string;
  mobiltelefon?: string;
  zahlungsziel?: number;
  kundenEmails?: string[];
  hatProjekte?: boolean;
  statistik?: KundeStatistik;
  /** Zahl der E-Mail-Verläufe für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  emailAnzahl?: number;
  projekte?: KundeProjektKurz[];
  anfragen?: KundeAnfrageKurz[];
  geschaeftsdokumente?: AusgangsGeschaeftsDokument[];
  notizen?: KundeNotiz[];
  /** Aus Datenschutzgründen gesperrt (Löschwunsch, Unterlagen müssen noch aufbewahrt werden). */
  gesperrt?: boolean;
  /** Zeitpunkt der Sperre (ISO-DateTime), nur bei gesperrt. */
  gesperrtAm?: string | null;
  /** Bis zu diesem Tag (ISO-Date) werden die Unterlagen aufbewahrt, nur bei gesperrt. */
  aufbewahrenBis?: string | null;
  /** Zeitpunkt der Anonymisierung (ISO-DateTime), null = nicht anonymisiert. */
  anonymisiertAm?: string | null;
  /** Ob der Kunde direkt gelöscht werden darf oder gesperrt werden muss (nur in der Akte). */
  loeschPruefung?: KundeLoeschPruefung;
}

export interface KundeLoeschPruefung {
  loeschbar: boolean;
  /** Fertige Klartexte wie „2 Projekte“, „3 Angebote/Rechnungen“. */
  hindernisse: string[];
  /**
   * Aufbewahrungsende bei einer Sperre (ISO-Date), null wenn löschbar. Bei
   * gesperrten Kunden frisch berechnet, kann also nach einer späteren
   * Gutschrift über `KundeDetail.aufbewahrenBis` hinausgehen.
   */
  aufbewahrenBis: string | null;
  /** Gesperrt, noch nicht anonymisiert und die Frist ist abgelaufen. */
  anonymisierbar?: boolean;
}

export interface LieferantStatistik {
  bestellungAnzahl?: number;
  artikelAnzahl?: number;
  gesamtKosten?: number;
  letzteAktivitaet?: string;
  lieferzeit?: number;
}

// ==================== Lieferant Dokumente ====================
export type LieferantDokumentTyp = 'ANGEBOT' | 'AUFTRAGSBESTAETIGUNG' | 'LIEFERSCHEIN' | 'WERKSTOFFZEUGNIS' | 'RECHNUNG' | 'GUTSCHRIFT' | 'SONSTIG';

export interface LieferantGeschaeftsdaten {
  dokumentNummer?: string;
  dokumentDatum?: string;
  betragNetto?: number;
  betragBrutto?: number;
  mwstSatz?: number;
  referenzNummer?: string;
  bestellnummer?: string;
  liefertermin?: string;
  aiConfidence?: number;
  // Zahlungsstatus
  zahlungsziel?: string;
  bezahlt?: boolean;
  bezahltAm?: string;
  bereitsGezahlt?: boolean;
  zahlungsart?: string;
  // Skonto-Konditionen
  skontoTage?: number;
  skontoProzent?: number;
  nettoTage?: number;
  tatsaechlichGezahlt?: number;
  mitSkonto?: boolean;
  // Neu: Flag für manuelle Prüfung bei fehlgeschlagener KI-Extraktion
  manuellePruefungErforderlich?: boolean;
  datenquelle?: string; // ZUGFERD, XML, AI, AI_FAILED, AI_ERROR
}


export interface LieferantProjektAnteil {
  id: number;
  projektId: number;
  projektName: string;
  auftragsnummer?: string;
  kostenstelleId?: number;
  kostenstelleName?: string;
  prozent: number;
  berechneterBetrag?: number;
  beschreibung?: string;
  zugeordnetVonName?: string;
  zugeordnetAm?: string;
}

export interface LieferantDokumentRef {
  id: number;
  typ: LieferantDokumentTyp;
  dokumentNummer?: string;
  dokumentDatum?: string;
}

export interface LieferantDokument {
  id: number;
  typ: LieferantDokumentTyp;
  originalDateiname: string;
  uploadDatum: string;
  url?: string;
  geschaeftsdaten?: LieferantGeschaeftsdaten;
  projektAnteile: LieferantProjektAnteil[];
  verknuepfteDokumente: LieferantDokumentRef[];
  uploadedByName?: string;
  /** Auf der Seite Bestellungen als erledigt ausgeblendet – der Beleg bleibt erhalten. */
  ausgeblendet?: boolean;
  /** Download-Adresse der Original-XML einer E-Rechnung; fehlt oder `null` = keine XML gespeichert. */
  originalXmlUrl?: string | null;
  /** `true` = das angezeigte PDF hat das Programm aus der XML erzeugt (Lesefassung). */
  lesefassung?: boolean;
}

// Dokumentenkette (gruppierte verknüpfte Dokumente)
export interface LieferantDokumentenKette {
  id: string;
  dokumente: LieferantDokument[];
  hauptDokumentNummer?: string;
  gesamtBetrag?: number;
}

export const LIEFERANT_DOKUMENT_TYPEN: { value: LieferantDokumentTyp; label: string; color: string }[] = [
  { value: 'ANGEBOT', label: 'Angebot', color: 'blue' },
  { value: 'AUFTRAGSBESTAETIGUNG', label: 'Auftragsbestätigung', color: 'purple' },
  { value: 'LIEFERSCHEIN', label: 'Lieferschein', color: 'amber' },
  { value: 'WERKSTOFFZEUGNIS', label: 'Werkstoffzeugnis', color: 'slate' },
  { value: 'RECHNUNG', label: 'Rechnung', color: 'rose' },
];

// ==================== Lieferant-Rollen ====================
export type LieferantRolle =
  | 'STAHLHANDEL'
  | 'SCHRAUBEN_NORMTEILE'
  | 'BESCHICHTUNG_VERZINKEN'
  | 'LACKIERER'
  | 'FERTIGTEILE_ZUKAUF'
  | 'ALUMINIUM_NE'
  | 'EDELSTAHL'
  | 'WERKZEUG_VERBRAUCH'
  | 'IT'
  | 'SONSTIGER';

export const LIEFERANT_ROLLEN: { value: LieferantRolle; label: string }[] = [
  { value: 'STAHLHANDEL', label: 'Stahlhandel' },
  { value: 'SCHRAUBEN_NORMTEILE', label: 'Schrauben & Normteile' },
  { value: 'BESCHICHTUNG_VERZINKEN', label: 'Beschichtung / Verzinkerei' },
  { value: 'LACKIERER', label: 'Lackierer' },
  { value: 'FERTIGTEILE_ZUKAUF', label: 'Fertigteile & Zukauf' },
  { value: 'ALUMINIUM_NE', label: 'Aluminium / NE-Metalle' },
  { value: 'EDELSTAHL', label: 'Edelstahl' },
  { value: 'WERKZEUG_VERBRAUCH', label: 'Werkzeug & Verbrauch' },
  { value: 'IT', label: 'IT' },
  { value: 'SONSTIGER', label: 'Sonstiger / Dienstleister' },
];

export interface LieferantNotiz {
  id: number;
  text: string;
  erstelltAm: string;
}

export interface LieferantReklamationBild {
  id: number;
  url: string;
  /** Verkleinerte Vorschau für die Galerie. Fehlt sie, wird auf `url` zurückgefallen. */
  vorschauUrl?: string;
  originalDateiname: string;
}

export interface LieferantReklamation {
  id: number;
  lieferantId: number;
  lieferantName: string;
  lieferscheinId?: number;
  lieferscheinNummer?: string;
  lieferscheinDateiname?: string;
  erstellerName: string;
  erstelltAm: string;
  beschreibung: string;
  status: string;
  /** Gehört zu einer Wareneingangskontrolle: bleibt als Nachweis, lässt sich nicht löschen. */
  ausWareneingang?: boolean;
  bilder: LieferantReklamationBild[];
}

export interface LieferantDetail extends Lieferant {
  statistik?: LieferantStatistik;
  dokumente?: LieferantDokument[];
  dokumenteAnzahl?: number; // Zahl für den Reiter; die Liste lädt der Reiter selbst nach
  /** Zahl der E-Mail-Verläufe für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  emailAnzahl?: number;
  notizenAnzahl?: number;
  notizen?: LieferantNotiz[];
  /** Zahl der Ansprechpartner für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  ansprechpartnerAnzahl?: number;
  /** Zahl der aktiven Bankverbindungen für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  bankverbindungAnzahl?: number;
}



export interface LeistungsFolder {
  id: string;
  name: string;
  parentId: string | null;
  leaf?: boolean;
}

export interface LeistungsService {
  id: string;
  name: string;
  description: string;
  price: number;
  unit: string;
  folderId: string;
}

export interface ProduktkategorieDto {
  id: number | string;
  bezeichnung: string;
  beschreibung?: string;
  pfad?: string;
  leaf?: boolean;
  parentId?: number | null;
  verrechnungseinheit?: Verrechnungseinheit;
  typischeRollen?: LieferantRolle[];
}

export interface Lieferant {
  id: number | string;
  lieferantenTyp?: string;
  rollen?: LieferantRolle[];
  lieferantenname?: string;
  /** Zweiter Name, unter dem die Firma im Betrieb bekannt ist. Wird bei der Freitextsuche mitgefunden. */
  aliasName?: string;
  eigeneKundennummer?: string;
  strasse?: string;
  plz?: string;
  ort?: string;
  telefon?: string;
  mobiltelefon?: string;
  /** Fertiger Anzeigetext aus der Liste/Suche, z. B. „Max Mustermann +2“; null = keine Ansprechpartner. */
  ansprechpartnerHinweis?: string | null;
  rabatt?: number;
  lieferzeit?: number;
  istAktiv?: boolean;
  bearbeiter?: string;
  kundenEmails?: string[];
  erfassungsDatum?: string;
  standardKostenstelleId?: number | null;
  standardKostenstelleName?: string;
  /**
   * true = Bei diesem Lieferanten wird im Voraus bezahlt. Eingehende Rechnungen
   * werden beim Import automatisch als bezahlt markiert und tauchen nicht in den
   * Offenen Posten auf, damit sie nicht ein zweites Mal überwiesen werden.
   */
  vorauskasse?: boolean;
}

/** Enum-Wert vom Backend: technischer Wert plus Klartext und Erklaerung. */
export interface Merkmal {
  name: string;
  anzeigename: string;
  erklaerung?: string;
}

export interface LieferantPreis {
  lieferantId: number;
  lieferantName: string;
  preis?: number;
}

export interface Artikel {
  id: number;
  externeArtikelnummer?: string;
  produktlinie?: string;
  produktname: string;
  produkttext?: string;
  /**
   * Pfad auf den Datei-Endpunkt des hinterlegten Produktbilds - fertig
   * aufgebaut vom Backend, hier nicht selbst zusammensetzen. Bei nahezu
   * allen Bestandsartikeln (noch) nicht gepflegt - das Backend liefert dann
   * ausdruecklich `null`, nicht nur ein fehlendes Feld.
   */
  vorschaubildUrl?: string | null;
  verpackungseinheit?: number;
  preiseinheit?: string;
  verrechnungseinheit?: string | { name: string; anzeigename?: string };
  preis?: number;
  preisDatum?: string;
  lieferantId?: number;
  lieferantenname?: string;
  kategorieId?: number;
  kategoriePfad?: string;
  werkstoffId?: number;
  werkstoffName?: string;
  kgProMeter?: number;

  // Guenstigster Preis - die Suche liefert eine Zeile je Artikel
  guenstigsterPreis?: number;
  guenstigsterLieferantId?: number;
  guenstigsterLieferantName?: string;
  guenstigsterPreisDatum?: string;
  anzahlLieferanten?: number;
  lieferantenpreise?: LieferantPreis[];

  // Technische Stammdaten
  artikelnummer?: string;
  /** Strichcode (EAN-8, UPC-A, EAN-13, GTIN-14), nur bei einem Teil der Artikel vorhanden. */
  ean?: string | null;
  /** Stand des Datensatzes: Beim Ändern der Stammdaten mitschicken, damit parallele Änderungen auffallen. */
  version?: number | null;
  profilform?: Merkmal;
  herstellverfahren?: Merkmal;
  fertigungszustand?: Merkmal;
  massnorm?: string;
  werkstoffnorm?: string;
  durchmesser?: number;
  hoehe?: number;
  breite?: number;
  wandstaerke?: number;
  stegdicke?: number;
  flanschdicke?: number;
  abmessung?: string;
  kgProQm?: number;
  mantelflaeche?: number;
  standardlaenge?: number;

  // Eignungen fuer die Kalkulation
  verzinkungsgeeignet?: boolean;
  pulverbeschichtungsgeeignet?: boolean;
  /** Nur für diesen Artikel festgelegte Eignung; leer = vom Werkstoff übernommen. */
  verzinkungsgeeignetEigen?: boolean | null;
  pulverbeschichtungsgeeignetEigen?: boolean | null;
  beschichtungshinweis?: string;

  // Angebotsfelder - was der Kunde auf Angebot/Rechnung liest
  /** Innensicht: hilft beim Wiederfinden im DocumentEditor, steht nicht auf dem Kundendokument. */
  kurzbeschreibung?: string;
  /** Rich-Text-HTML, das der Kunde auf PDF und Freigabe-Seite liest. */
  beschreibung?: string;
  /** Aufschlag auf den Einkaufspreis in Prozent. */
  verkaufsaufschlagProzent?: number;
  /** Der Aufschlag, der tatsächlich gilt (Artikel, sonst Kategorie, sonst allgemein), und woher er kommt. */
  wirksamProzent?: number | null;
  wirksamQuelle?: 'ARTIKEL' | 'KATEGORIE' | 'ALLGEMEIN' | 'KEINER';
  wirksamVon?: string | null;
  /** Einheit der Dokumentposition: lfm, m², kg oder Stk. */
  positionsEinheit?: string;
  /** Vorgeschlagener Einzelpreis inklusive Aufschlag. */
  positionsEinzelpreis?: number;
  /** OK | KEIN_AUFSCHLAG | KEIN_PREIS | KEIN_GEWICHT */
  preisHinweis?: 'OK' | 'KEIN_AUFSCHLAG' | 'KEIN_PREIS' | 'KEIN_GEWICHT';
}

/** Ein Lieferant mit seiner Artikelnummer und seinem aktuellen Preis. */
export interface ArtikelLieferantEintrag {
  preisId: number;
  lieferantId: number;
  lieferantName: string;
  externeArtikelnummer?: string;
  preis?: number;
  preisDatum?: string;
  quelle?: Merkmal;
  notiz?: string;
  guenstigster: boolean;
  aufschlagProzent?: number;
}

/** Ein Preisstand aus der Historie. */
export interface ArtikelPreisstand {
  preisId: number;
  lieferantId?: number;
  lieferantName?: string;
  preis?: number;
  preisDatum?: string;
  quelle?: Merkmal;
  notiz?: string;
  aktuell: boolean;
}

export interface ArtikelDetail {
  artikel: Artikel;
  lieferanten: ArtikelLieferantEintrag[];
  preisverlauf: ArtikelPreisstand[];
}

// ==================== Artikel Bilder & Unterlagen ====================

/**
 * VORSCHAUBILD ist das grosse Produktbild, alle anderen Typen sind
 * Zusatzunterlagen (siehe {@link ARTIKEL_DOKUMENT_TYPEN} fuer deren
 * Klartext-Beschriftung in der Oberflaeche).
 */
export type ArtikelDokumentTyp =
  | 'VORSCHAUBILD'
  | 'ZULASSUNG'
  | 'ZEICHNUNG'
  | 'DATENBLATT'
  | 'MONTAGEANLEITUNG'
  | 'SONSTIGES';

/** Auswahlbare Typen fuer Zusatzunterlagen - VORSCHAUBILD bekommt eine eigene Upload-Fläche. */
export const ARTIKEL_DOKUMENT_TYPEN: { value: ArtikelDokumentTyp; label: string }[] = [
  { value: 'ZULASSUNG', label: 'Zulassung' },
  { value: 'ZEICHNUNG', label: 'Zeichnung' },
  { value: 'DATENBLATT', label: 'Datenblatt' },
  { value: 'MONTAGEANLEITUNG', label: 'Montageanleitung' },
  { value: 'SONSTIGES', label: 'Sonstiges' },
];

/** Ein Bild oder eine Unterlage zu einem Artikel (Backend: ArtikelDokumentDto). */
export interface ArtikelDokument {
  id: number;
  originalDateiname: string;
  typ: ArtikelDokumentTyp;
  beschreibung?: string;
  erstelltAm?: string;
  dateigroesseBytes?: number;
  /** Fertiger Pfad auf den Datei-Endpunkt - hier nicht selbst zusammensetzen. */
  url: string;
}

export interface Abteilung {
  id: number;
  name: string;
}

export interface Mitarbeiter {
  id: number;
  vorname: string;
  nachname: string;
  strasse?: string;
  plz?: string;
  ort?: string;
  email?: string;
  stundenlohn?: number;
  geburtstag?: string;
  eintrittsdatum?: string;
  aktiv?: boolean;
  abteilungId?: number;
  abteilungName?: string;
}

export interface Arbeitsgang {
  id: number;
  beschreibung: string;
  abteilungId: number | null;
  abteilungName: string | null;
  stundensatz: number | null;
  stundensatzJahr: number | null;
}

export type VerrechnungseinheitName = 'LAUFENDE_METER' | 'QUADRATMETER' | 'KILOGRAMM' | 'STUECK';

export interface Verrechnungseinheit {
  name: VerrechnungseinheitName;
  anzeigename: string;
}

export const VERRECHNUNGSEINHEITEN: Verrechnungseinheit[] = [
  { name: 'LAUFENDE_METER', anzeigename: 'Laufende Meter' },
  { name: 'QUADRATMETER', anzeigename: 'Quadratmeter' },
  { name: 'KILOGRAMM', anzeigename: 'Kilogramm' },
  { name: 'STUECK', anzeigename: 'Stück' },
];

export interface Produktkategorie {
  id: number;
  bezeichnung: string;
  bildUrl?: string;
  beschreibung?: string;
  verrechnungseinheit?: Verrechnungseinheit;
  pfad?: string;
  leaf: boolean;
  projektAnzahl?: number;
}

// ==================== Analyse DTOs ====================
export interface ProjektArbeitsgangAnalyse {
  arbeitsgangId: number;
  arbeitsgangBeschreibung: string;
  stundenProEinheit: number;
}

export interface ProjektAnalyse {
  id: number;
  auftragsnummer: string;
  kunde: string;
  bildUrl?: string;
  masseinheit: number;
  zeitGesamt: number;
  arbeitsgaenge: ProjektArbeitsgangAnalyse[];
  ausreisser?: boolean;
}

export interface ArbeitsgangAnalyse {
  arbeitsgangId: number;
  arbeitsgangBeschreibung: string;
  durchschnittStundenProEinheit: number;
}

export interface ProduktkategorieAnalyse {
  projektAnzahl: number;
  durchschnittlicheZeit: number;
  fixzeit: number;
  steigung: number;
  verrechnungseinheit: string;
  projekte: ProjektAnalyse[];
  arbeitsgangAnalysen: ArbeitsgangAnalyse[];
  rQuadrat: number;
  residualStdAbweichung: number;
  datenpunkte: number;
}

export interface ZeitprognoseDto {
  prognostizierteStunden: number;
  fixzeit: number;
  steigung: number;
  rQuadrat: number;
  residualStdAbweichung: number;
  datenpunkte: number;
  kategorieId: number;
  kategorieName: string;
  verrechnungseinheit: string;
}

// ==================== Projekt DTOs ====================
/** Wie das Projekt abgerechnet wird – Werte wie im Backend-Enum `ProjektArt`. */
export type ProjektArt = 'PAUSCHAL' | 'REGIE' | 'INTERN' | 'GARANTIE';

export interface Projekt {
  id: number;
  bauvorhaben: string;
  kunde?: string;
  kundenId?: number;
  kundennummer?: string;
  auftragsnummer?: string;
  anlegedatum?: string;
  abschlussdatum?: string;
  bruttoPreis?: number;
  /** Auftragssumme ohne Umsatzsteuer, vom Server gerechnet. */
  nettoPreis?: number | null;
  bezahlt: boolean;
  abgeschlossen?: boolean;
  strasse?: string;
  plz?: string;
  ort?: string;
  kurzbeschreibung?: string;
  bildUrl?: string;
  projektArt?: ProjektArt;
}

export interface ProjektZeit {
  id: number;
  arbeitsgangBeschreibung: string;
  anzahlInStunden: number;
  stundensatz: number;
  mitarbeiterVorname?: string;
  mitarbeiterNachname?: string;
  produktkategorie?: ProduktkategorieDto;
}

export interface Materialkosten {
  id: number;
  beschreibung: string;
  externeArtikelnummer?: string;
  monat?: number;
  betrag: number;
  rechnungsnummer?: string;
}

// Nested Produktkategorie object in ProjektProduktkategorie
export interface ProjektProduktkategorieNested {
  id: number;
  bezeichnung: string;
  bildUrl?: string;
  beschreibung?: string;
  verrechnungseinheit?: Verrechnungseinheit;
  pfad?: string;
  leaf?: boolean;
}

export interface ProjektProduktkategorie {
  produktkategorie: ProjektProduktkategorieNested;
  menge: number;
}

// ==================== Dokument DTOs ====================
export type DokumentGruppe =
  | 'BILDER'
  | 'GESCHAEFTSDOKUMENTE'
  | 'PLANUNGSDOKUMENTE'
  | 'KALKULATIONSDOKUMENTE'
  | 'DOKUMENTATION_1090'
  | 'EINGANGSRECHNUNGEN'
  | 'DIVERSE_DOKUMENTE';

/** `hinweis`: kurze Beispiele neben dem Ordnernamen. */
export const DOKUMENT_GRUPPEN: { value: DokumentGruppe; label: string; hinweis?: string }[] = [
  { value: 'BILDER', label: 'Bilder' },
  { value: 'GESCHAEFTSDOKUMENTE', label: 'Geschäftsdokumente' },
  { value: 'PLANUNGSDOKUMENTE', label: 'Planungsdokumente' },
  { value: 'KALKULATIONSDOKUMENTE', label: 'Kalkulationsdokumente' },
  { value: 'DOKUMENTATION_1090', label: 'Zertifizierungsunterlagen', hinweis: 'z. B. EN 1090, Werkstoffzeugnisse' },
  { value: 'EINGANGSRECHNUNGEN', label: 'Eingangsrechnungen' },
  { value: 'DIVERSE_DOKUMENTE', label: 'Diverse Dokumente' },
];

export interface ProjektDokument {
  id: number;
  originalDateiname: string;
  gespeicherterDateiname?: string;  // UUID-prefixed filename for download URL
  dateityp?: string;
  url: string;
  /** Verkleinertes Vorschaubild (max. 300 px) für die Kachelansicht. */
  thumbnailUrl?: string;
  netzwerkPfad?: string;
  /** Excel, HiCAD oder Tenado: Frühere Stände lassen sich aufheben. */
  staendeMoeglich?: boolean;
  /** Frühere Stände werden für diese Datei aufgehoben. */
  staendeAktiv?: boolean;
  dokumentGruppe: DokumentGruppe;
  uploadDatum?: string;
  emailVersandDatum?: string;
  rechnungsnummer?: string;
  rechnungsdatum?: string;
  faelligkeitsdatum?: string;
  geschaeftsdokumentart?: string;
  mahnstufe?: string;
  referenzDokumentId?: number;
  referenzDokumentNummer?: string;
  mahnung?: boolean;
  rechnungsbetrag?: number;
  bezahlt?: boolean;
  projektId?: number;
  projektAuftragsnummer?: string;
  projektKunde?: string;
  projektKategorie?: string;
  // Lieferant für Dokumentzuordnung
  lieferant?: { id: number; lieferantenname: string };
  // Uploader-Info
  uploadedByVorname?: string;
  uploadedByNachname?: string;
}

// Geschäftsdokument (Rechnungen, Anfragen, Auftragsbestätigungen, etc.)
export interface ProjektGeschaeftsdokument {
  id: number;
  dokumentid: string;              // Dokumentnummer (Rechnungsnummer, Anfragenummer, etc.)
  geschaeftsdokumentart: string;   // Rechnung, Anfrage, Auftragsbestätigung, Zeichnung, Mahnung
  originalDateiname: string;
  url: string;
  netzwerkPfad?: string;
  rechnungsdatum?: string;
  faelligkeitsdatum?: string;
  bruttoBetrag?: number;
  bezahlt?: boolean;
  mahnstufe?: string;
}

// Dokumenttypen für E-Mail-Templates (matches backend Dokumenttyp enum)
export type GeschaeftsdokumentTyp =
  | 'ANGEBOT'
  | 'AUFTRAGSBESTAETIGUNG'
  | 'TEILRECHNUNG'
  | 'ABSCHLAGSRECHNUNG'
  | 'SCHLUSSRECHNUNG'
  | 'ZAHLUNGSERINNERUNG'
  | 'ERSTE_MAHNUNG'
  | 'ZWEITE_MAHNUNG'
  | 'STORNORECHNUNG'
  | 'GUTSCHRIFT';

export const GESCHAEFTSDOKUMENT_TYPEN: { value: GeschaeftsdokumentTyp; label: string }[] = [
  { value: 'ANGEBOT', label: 'Angebot' },
  { value: 'AUFTRAGSBESTAETIGUNG', label: 'Auftragsbestätigung' },
  { value: 'TEILRECHNUNG', label: 'Teilrechnung' },
  { value: 'ABSCHLAGSRECHNUNG', label: 'Abschlagsrechnung' },
  { value: 'SCHLUSSRECHNUNG', label: 'Schlussrechnung' },
  { value: 'ZAHLUNGSERINNERUNG', label: 'Zahlungserinnerung' },
  { value: 'ERSTE_MAHNUNG', label: '1. Mahnung' },
  { value: 'ZWEITE_MAHNUNG', label: '2. Mahnung' },
  { value: 'STORNORECHNUNG', label: 'Stornorechnung' },
  { value: 'GUTSCHRIFT', label: 'Gutschrift' },
];

export interface ArtikelInProjekt {
  id: number;
  artikelId: number;
  artikelNummer?: string;
  externeArtikelnummer?: string;
  produktname?: string;
  produkttext?: string;
  beschreibung?: string;
  stueckzahl?: number;
  meter?: number;
  kilogramm?: number;
  einzelpreis?: number;
  /** Was die Position insgesamt kostet - Einzelpreis mal Menge. */
  gesamtpreis?: number;
  preisProStueck?: number;
  lieferantName?: string;
  /**
   * Aus dem eigenen Lager entnommen. Nur diese Positionen zaehlen als
   * Materialkosten; bestellte Ware kommt spaeter per Lieferantenrechnung
   * herein und wuerde sonst doppelt in der Nachkalkulation stehen.
   */
  ausLager?: boolean;
  /** false heisst "muss noch bestellt werden" - siehe offene Bestellliste. */
  bestellt?: boolean;
}

export interface ProjektDetail extends Projekt {
  kundeDto?: KundeDetail;
  kundenEmails?: string[];
  materialkosten?: Materialkosten[];
  artikel?: ArtikelInProjekt[];
  produktkategorien?: ProjektProduktkategorie[];
  zeiten?: ProjektZeit[];
  /** Zahl der E-Mail-Verläufe für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  emailAnzahl?: number;
  gesamtKilogramm?: number;
}

// ==================== Anfrage DTOs ====================
export interface Anfrage {
  id: number;
  kundenId?: number;
  kundenName?: string;
  bauvorhaben: string;
  kundennummer?: string;
  /** Eigene Nummer der Anfrage; null, wenn der Betrieb für Anfragen keine Nummern vergibt. */
  anfragenummer?: string | null;
  /** Nummer des Angebots zur Anfrage (nicht die eigene Nummer der Anfrage). */
  anfragesnummer?: string;
  betrag?: number;
  /** Betrag ohne Umsatzsteuer, vom Server gerechnet. */
  betragNetto?: number | null;
  kundenEmails?: string[];
  emailVersandDatum?: string;
  projektId?: number;
  anlegedatum?: string;
  bildUrl?: string;
  projektStrasse?: string;
  projektPlz?: string;
  projektOrt?: string;
  kurzbeschreibung?: string;
  abgeschlossen?: boolean;
  /** Kam über das Anfrage-Formular der Webseite (nur in der Seitenliste gesetzt). */
  ausWebseite?: boolean;
  // Erweiterte Kundendaten
  kundenStrasse?: string;
  kundenPlz?: string;
  kundenOrt?: string;
  kundenTelefon?: string;
  kundenMobiltelefon?: string;
  kundenAnsprechpartner?: string;
  kundenAnrede?: string;
}

export interface AnfrageDokument {
  id: number;
  originalDateiname: string;
  dateityp?: string;
  url: string;
  netzwerkPfad?: string;
  dokumentGruppe?: DokumentGruppe;
  uploadDatum?: string;
  emailVersandDatum?: string;
  anrede?: string;
  rechnungsnummer?: string;
  rechnungsdatum?: string;
  faelligkeitsdatum?: string;
  geschaeftsdokumentart?: string;
  rechnungsbetrag?: number;
  bezahlt?: boolean;
}

export interface AnfrageDetail extends Anfrage {
  /** Zahl der E-Mail-Verläufe für die Reiter-Beschriftung; die Liste lädt der Reiter selbst. */
  emailAnzahl?: number;
  dokumente?: AnfrageDokument[];
}

// ==================== Formularwesen DTOs ====================
export type FormBlockType =
  | 'heading'
  | 'text'
  | 'doknr'
  | 'projektnr'
  | 'kundennummer'
  | 'kunde'
  | 'adresse'
  | 'dokumenttyp'
  | 'datum'
  | 'seitenzahl'
  | 'logo'
  | 'table';

export interface FormBlockStyles {
  fontSize?: number;
  fontWeight?: string;
  color?: string;
  textAlign?: 'left' | 'center' | 'right';
}

export interface FormBlock {
  id: string;
  type: FormBlockType;
  page: number;
  x: number;
  y: number;
  z: number;
  width: number;
  height: number;
  content?: string;
  styles?: FormBlockStyles;
  // For table blocks: column widths in pixels
  tableColumns?: {
    pos: number;
    menge: number;
    me: number;
    bezeichnung: number;
    ep: number;
    gp: number;
  };
}

export interface FormTemplate {
  name?: string;
  html: string;
  placeholders?: string[];
  assignedDokumenttypen?: string[];
  assignedUserIds?: number[];
  modified?: string;
  created?: string;
}

export interface FormTemplateListItem {
  name: string;
  modified?: string;
  created?: string;
  assignedDokumenttypen?: string[];
}

export interface FrontendUser {
  id: number;
  displayName: string;
}

// Offene Posten / Outstanding Invoice Item
export type Mahnstufe = 'ZAHLUNGSERINNERUNG' | 'ERSTE_MAHNUNG' | 'ZWEITE_MAHNUNG';

export interface OffenerPosten {
  id: number;
  originalDateiname?: string;
  dateityp?: string;
  url?: string;
  dokumentGruppe?: string;
  uploadDatum?: string;
  emailVersandDatum?: string;
  rechnungsnummer?: string;
  rechnungsdatum?: string;
  /** `null` bei einer Mahnung, die noch nicht gedruckt ist. */
  faelligkeitsdatum?: string | null;
  rechnungsbetrag?: number;
  /** Brutto der gebuchten Gutschriften zu dieser Rechnung (0 ohne Gutschrift). */
  gutgeschrieben?: number;
  /** Rechnungsbetrag minus Gutschriften; null, wenn der Server ihn nicht kennt. */
  offenerBetrag?: number | null;
  geschaeftsdokumentart?: string;
  bezahlt: boolean;
  /** Skonto der Rechnung; ohne Skonto alle `null`. */
  skontoProzent?: number | null;
  skontoTage?: number | null;
  /** Letzter Tag mit Skonto (`yyyy-MM-dd`, zählt mit). */
  skontoFrist?: string | null;
  skontoAbgelaufen?: boolean | null;
  /** Offener Betrag minus Skonto, egal ob die Frist noch läuft. */
  betragMitSkonto?: number | null;
  /** Tag des Geldeingangs; `null` bei bezahlt = Datum unbekannt (älterer Haken). */
  bezahltAm?: string | null;
  gezahltBrutto?: number | null;
  /** Was der Kunde weniger gezahlt hat; `null` = nichts. */
  abzugBrutto?: number | null;
  abzugNetto?: number | null;
  abzugSteuer?: number | null;
  abzugArt?: 'SKONTO' | 'NACHLASS' | null;
  mahnung: boolean;
  mahnstufe?: Mahnstufe;
  referenzDokumentId?: number;
  referenzDokumentNummer?: string;
  /** Mahnung ohne E-Mail-Adresse des Kunden: nur angelegt, wird gedruckt und per Post verschickt. */
  perPost?: boolean;
  /** Tag des ersten Drucks (`yyyy-MM-dd`), `null` = noch nicht gedruckt. */
  gedrucktAm?: string | null;
  projektId?: number;
  projektAuftragsnummer?: string;
  projektKunde?: string;
}

// ==================== Ausgangs-Geschäftsdokumente ====================

export type AusgangsGeschaeftsDokumentTyp =
  | 'ANGEBOT'
  | 'NACHTRAGSANGEBOT'
  | 'AUFTRAGSBESTAETIGUNG'
  | 'RECHNUNG'
  | 'TEILRECHNUNG'
  | 'ABSCHLAGSRECHNUNG'
  | 'SCHLUSSRECHNUNG'
  | 'GUTSCHRIFT'
  | 'STORNO'
  | 'ZAHLUNGSERINNERUNG'
  | 'ERSTE_MAHNUNG'
  | 'ZWEITE_MAHNUNG';

export const AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN: { value: AusgangsGeschaeftsDokumentTyp; label: string }[] = [
  { value: 'ANGEBOT', label: 'Angebot' },
  { value: 'NACHTRAGSANGEBOT', label: 'Nachtragsangebot' },
  { value: 'AUFTRAGSBESTAETIGUNG', label: 'Auftragsbestätigung' },
  { value: 'RECHNUNG', label: 'Rechnung' },
  { value: 'TEILRECHNUNG', label: 'Teilrechnung' },
  { value: 'ABSCHLAGSRECHNUNG', label: 'Abschlagsrechnung' },
  { value: 'SCHLUSSRECHNUNG', label: 'Schlussrechnung' },
  { value: 'GUTSCHRIFT', label: 'Gutschrift' },
  { value: 'STORNO', label: 'Stornorechnung' },
  { value: 'ZAHLUNGSERINNERUNG', label: 'Zahlungserinnerung' },
  { value: 'ERSTE_MAHNUNG', label: '1. Mahnung' },
  { value: 'ZWEITE_MAHNUNG', label: '2. Mahnung' },
];

export interface AusgangsGeschaeftsDokument {
  id: number;
  dokumentNummer: string;
  typ: AusgangsGeschaeftsDokumentTyp;
  datum: string;
  betreff?: string;
  betragNetto?: number;
  betragBrutto?: number;
  /** Art der Umsatzsteuer; bestimmt der Server. */
  steuerart?: Steuerart;
  /** Anteil, z. B. 0,19. */
  mwstSatz?: number;
  /** Satz für das Dokument ohne Umsatzsteuer, z. B. „Steuerfrei als Kleinunternehmer …“. */
  steuerHinweis?: string | null;
  /** Nur im Einzelabruf: Ziel zum Umstellen, wenn das Dokument abweicht und umstellbar wäre. */
  steuerartVorschlag?: Steuerart | null;
  /** Warum der Server das Umstellen vorschlägt; null ohne Vorschlag. */
  steuerartVorschlagGrund?: SteuerartVorschlagGrund | null;
  /** Nur im Einzelabruf: warum das Umstellen gerade nicht geht. */
  steuerartSperrgrund?: string | null;
  /** Nur im Einzelabruf: Schalter für § 13b; null = hier gibt es keinen. */
  bauleistung?: Bauleistung | null;
  mwstBetrag?: number;
  abschlagsNummer?: number;
  zahlungszielTage?: number;
  /** Skonto des Dokuments; beides null = keines. */
  skontoProzent?: number | null;
  skontoTage?: number | null;
  /** Was dem Kunden in einem früheren Dokument zugesagt ist; weniger nur mit `skontoAbweichungBestaetigt`. */
  skontoZusage?: SkontoZusage | null;
  /** Tag der Arbeit bzw. Beginn (ISO); null = nichts eingetragen. */
  leistungsdatum?: string | null;
  /** Ende des Zeitraums (ISO); null = ein einzelner Tag. */
  leistungsdatumBis?: string | null;
  versandDatum?: string;
  // Status
  gebucht: boolean;
  gebuchtAm?: string;
  storniert: boolean;
  storniertAm?: string;
  /** Kunde hat das Dokument digital angenommen → gesperrt für Bearbeitung */
  digitalAngenommen?: boolean;
  bearbeitbar: boolean;
  // Projekt
  projektId?: number;
  projektBauvorhaben?: string;
  projektnummer?: string;
  // Anfrage
  anfrageId?: number;
  // Kunde (Rechnungsadresse)
  kundeId?: number;
  kundennummer?: string;
  kundenName?: string;
  rechnungsadresse?: string;
  /** Nur gesetzt wenn der User die Adresse manuell überschrieben hat. */
  rechnungsadresseOverride?: string;
  // Vorgänger
  vorgaengerId?: number;
  vorgaengerNummer?: string;
  /** Am neuen Entwurf: stornierte Rechnung, aus der er übernommen wurde. */
  ersatzFuerId?: number | null;
  ersatzFuerNummer?: string | null;
  /** An der stornierten Rechnung: neue Rechnung, die sie ersetzt. */
  ersetztDurchId?: number | null;
  ersetztDurchNummer?: string | null;
  positionenJson?: string;
  // Ersteller
  erstelltVonId?: number;
  erstelltVonName?: string;
  /** Direkter PDF-URL — derzeit nur für virtuelle Mahn-Einträge gesetzt. */
  pdfUrl?: string;
  /** Steigt bei jedem Wiederherstellen eines Stands; geht beim Speichern mit (409, wenn veraltet). */
  wiederherstellungsZaehler?: number;
}

/**
 * Rahmen fuer eine Gutschrift zu einer gebuchten Rechnung
 * (`GET /api/ausgangs-dokumente/{rechnungId}/gutschrift-rahmen`). Alle Betraege positiv.
 */
export interface GutschriftRahmen {
  rechnungId: number;
  rechnungNummer: string;
  rechnungBrutto: number;
  rechnungNetto: number;
  /** Gebuchte und Entwurfs-Gutschriften zu dieser Rechnung, ohne stornierte. */
  bereitsGutgeschriebenBrutto: number;
  bereitsGutgeschriebenNetto: number;
  hoechstensNetto: number;
  hoechstensBrutto: number;
  mwstSatz: number;
}

export interface AusgangsGeschaeftsDokumentErstellen {
  typ: AusgangsGeschaeftsDokumentTyp;
  datum?: string;
  betreff?: string;
  betragNetto?: number;
  zahlungszielTage?: number;
  /** Fehlt `skontoAktiv`, nimmt der Server, was für den Kunden gilt. */
  skontoAktiv?: boolean;
  skontoProzent?: number | null;
  skontoTage?: number | null;
  leistungsdatum: string | null;
  leistungsdatumBis: string | null;
  htmlInhalt?: string;
  positionenJson?: string;
  projektId?: number;
  anfrageId?: number;
  kundeId?: number;
  vorgaengerId?: number;
  // Rechnungsadresse-Override (nur für dieses Dokument)
  rechnungsadresseOverride?: string;
}

// ==================== Abrechnungsverlauf ====================

export interface AbrechnungspositionDto {
  id: number;
  dokumentNummer: string;
  typ: AusgangsGeschaeftsDokumentTyp;
  datum: string;
  betragNetto: number;
  abschlagsNummer?: number;
  storniert: boolean;
}

export interface AbrechnungsverlaufDto {
  basisdokumentId: number;
  basisdokumentNummer: string;
  basisdokumentTyp: AusgangsGeschaeftsDokumentTyp;
  basisdokumentBetragNetto: number;
  positionen: AbrechnungspositionDto[];
  bereitsAbgerechnet: number;
  restbetrag: number;
  bereitsAbgerechneteBlockIds?: string[];
  /**
   * Rohes positionenJson des Basisdokuments. Der Dokument-Editor benennt daraus,
   * welche Leistungen in einer Schlussrechnung entfallen bzw. dazugekommen sind.
   */
  basisdokumentPositionenJson?: string | null;
  /**
   * Nummer der nicht stornierten Rechnung oder Schlussrechnung, die den Auftrag
   * abschliesst (ueber die Kette Angebot <-> AB). Gesetzt = keine weitere Rechnung
   * moeglich, restbetrag ist dann 0. Fehlt bei aelteren Backends.
   */
  abschliessendeRechnungNummer?: string | null;
  /** Umsatzsteuer, die die nächste Rechnung aus diesem Vorgang bekommt. */
  naechsteSteuerart?: Steuerart;
  naechsterSteuersatz?: number;
}

// ===== Kasse und Belege =====

export type BelegStatus = 'NEU' | 'VALIDIERT' | 'VERWORFEN';
export type SachkontoTyp = 'AUFWAND' | 'ERTRAG' | 'PRIVAT' | 'NEUTRAL';

export interface Sachkonto {
  id: number;
  nummer?: string | null;
  bezeichnung: string;
  kontoTyp: SachkontoTyp;
  beschreibung?: string | null;
  aktiv: boolean;
  sortierung: number;
}

export interface Zahlungsart {
  id: number;
  bezeichnung: string;
  aktiv: boolean;
  sortierung: number;
}

export type BelegKategorie =
  | 'UNZUGEORDNET'
  | 'KASSE_EINNAHME'
  | 'KASSE_AUSGABE'
  | 'PRIVATENTNAHME'
  | 'PRIVATEINLAGE'
  | 'BANK'
  | 'KREDITKARTE'
  | 'SONSTIGER_BELEG';
export type KiStatus = 'PENDING' | 'LAEUFT' | 'DONE' | 'FAILED';

export type AufteilungsModus = 'VOLLSTAENDIG' | 'TEILWEISE';

export interface BelegPosition {
  id: number;
  sortierung: number;
  beschreibung?: string | null;
  menge?: number | null;
  einheit?: string | null;
  einzelpreis?: number | null;
  betragNetto?: number | null;
  betragBrutto?: number | null;
  mwstSatz?: number | null;
  istFuerFirma: boolean;
}

export interface Beleg {
  id: number;
  belegKategorie: BelegKategorie;
  dokumentTyp?: string | null;
  istUmbuchung?: boolean | null;
  status: BelegStatus;
  kiAnalyseStatus: KiStatus;
  belegDatum?: string | null;
  belegNummer?: string | null;
  beschreibung?: string | null;
  betragNetto?: number | null;
  betragBrutto?: number | null;
  mwstSatz?: number | null;
  zahlungsart?: string | null;
  lieferantId?: number | null;
  lieferantName?: string | null;
  sachkontoId?: number | null;
  sachkontoBezeichnung?: string | null;
  sachkontoNummer?: string | null;
  sachkontoTyp?: SachkontoTyp | null;
  kiVorgeschlagenerLieferant?: string | null;
  kiConfidence?: number | null;
  // Ergebnis des Kostenkonto-Agenten. Der Server liefert das schon lange mit
  // (BelegDto.Response) — bis Issue #61 wurde es im UI nur nie angezeigt, der
  // Buchhalter sah nur "KI fertig" und ein leeres Konto-Feld.
  kiVorgeschlagenerSachkontoId?: number | null;
  kiVorgeschlagenerSachkontoBezeichnung?: string | null;
  kiKostenkontoConfidence?: number | null;
  kiKostenkontoBegruendung?: string | null;
  kiFehlerText?: string | null;
  originalDateiname?: string | null;
  mimeType?: string | null;
  uploadDatum: string;
  uploadedByName?: string | null;
  validiertAm?: string | null;
  validiertVonName?: string | null;
  notiz?: string | null;
  eingangsrechnungId?: number | null;
  // Beleg-Aufteilung (Issue #58): bei TEILWEISE ist nur ein Teil des Belegs
  // betrieblich. Die Firma-Felder sind dann gefuellt; bei VOLLSTAENDIG null.
  aufteilungsModus?: AufteilungsModus | null;
  betragFirmaNetto?: number | null;
  betragFirmaBrutto?: number | null;
  betragFirmaMwst?: number | null;
  positionen?: BelegPosition[] | null;
  // Festschreibung (GoBD): sobald der Monat abgeschlossen ist, sind Datum,
  // Betrag, MwSt, Art der Buchung, Zahlungsart, Verwendungszweck und
  // Belegnummer gesperrt. Die Kontierung bleibt bedienbar.
  laufendeNummer?: number | null;
  festgeschrieben?: boolean | null;
  festgeschriebenAm?: string | null;
  stornoFuerBelegId?: number | null;
  storniertDurchBelegId?: number | null;
  storniertAm?: string | null;
  stornoGrund?: string | null;
  // Neu (Spec 2026-09-09, Datenmodell): woher der Beleg stammt und ob er
  // bereits an eine Ausgangsrechnung gekoppelt ist. Alles optional, aendert
  // fuer sich genommen kein Verhalten der Task-9-Komponenten.
  quelle?: 'SCAN' | 'QUITTUNG' | 'EIGENBELEG' | 'TRANSFER' | null;
  gegenpartei?: string | null;
  ausgangsrechnungId?: number | null;
  kiZahlungsart?: string | null;
  kiBelegdatum?: string | null;
  kiBetragBrutto?: number | null;
  kiKostenkontoHinweis?: string | null;
  /** Zahlstand der eigenen Rechnung, ohne eine die Wahl aus dem Prüffenster; null = nie gewählt. */
  eingangsrechnungBezahlt?: boolean | null;
  eingangsrechnungBezahltAm?: string | null;
  /** Nur am ungeprüften Beleg: Woher der Server weiß, dass die Rechnung schon bezahlt ist. */
  zahlstandVorschlag?: { bezahlt: boolean; grund: 'VORAUSKASSE' | 'LAUT_RECHNUNG' } | null;
  vorschlagSachkonto?: BelegVorschlag | null;
  /** Nur in der Antwort auf das Speichern gefüllt: Wo der Beleg jetzt steht. */
  uebernahme?: BelegUebernahme | null;
  /** Papier beim Lieferanten, das dieser Beleg nur wiederholt. In Listen leer. */
  vorhandenesDokument?: VorhandenesDokument | null;
  /** Auf welche Seite der Beleg gehört: Bargeld auf „Kasse“, alles andere auf „Belege“. */
  seite?: BelegSeite | null;
  /** Wohin der Beleg nach dem Prüfen gehört bzw. wo er steht. */
  platz?: BelegPlatz | null;
  /** Projekt oder Kostenstelle; bei mehreren Anteilen steht nur `anzahl`. */
  zuordnung?: BelegZuordnung | null;
  /** Weitere Dateien am Beleg, z. B. die unterschriebene Lohnquittung. In Listen leer. */
  anhaenge?: BelegAnhang[] | null;
}

export type BelegSeite = 'KASSE' | 'BELEGE';

export type BelegPlatz =
  | 'KASSE'
  | 'KASSE_UND_RECHNUNGEN'
  | 'RECHNUNGEN'
  | 'RECHNUNGEN_UND_OFFENE_POSTEN'
  | 'KASSENBONS'
  | 'BESTELLUNGEN';

export interface BelegZuordnung {
  projektId: number | null;
  projektName: string | null;
  kostenstelleId: number | null;
  kostenstelleName: string | null;
  anzahl: number;
}

export interface BelegAnhang {
  id: number;
  dateiname: string;
  mimeType: string;
  hochgeladenAm: string;
}

/**
 * Was beim Speichern mit einem Beleg samt Lieferant passiert ist: in Offene Posten, in der
 * Kette unter Bestellungen, Rechnung gab es schon, oder dort bewusst nichts geändert.
 */
export type BelegUebernahme = 'OFFENE_POSTEN' | 'BESTELLUNGEN' | 'SCHON_VORHANDEN' | 'UNVERAENDERT';

export interface VorhandenesDokument {
  dokumentTyp: string;
  dokumentNummer: string | null;
  /** Tatsächlicher Stand; null bei Arten, die niemand bezahlt. */
  bezahlt: boolean | null;
  /** Zahldatum, JJJJ-MM-TT; null oder leer, wenn es keins gibt. */
  bezahltAm?: string | null;
  /** Warum es trotz Zahlung offen bleibt; null, wenn der Grund nicht sicher ist. */
  offenWeil: 'BETRAG_WEICHT_AB' | 'TEILS_PRIVAT' | 'WIEDER_GEOEFFNET' | null;
}

export interface BelegVorschlag {
  id: number;
  nummer?: string | null;
  bezeichnung: string;
  quelle: 'KI' | 'HISTORIE' | 'LIEFERANT_STANDARD';
  begruendung?: string | null;
}

export type EhegattengehaltZahlweg = 'BAR' | 'UEBERWEISUNG';

export interface KasseEinstellung {
  id?: number | null;
  mindestbestand: number;
  ehegattengehaltAktiv: boolean;
  /** Nur lesend: Monatslohn der Person im laufenden Monat (fester Monatslohn oder Minijob-Grenze). */
  ehegattengehaltBetrag?: number | null;
  ehegattengehaltTag?: number | null;
  /** Mitarbeiter, der das Ehegattengehalt bekommt; der Betrag kommt von ihm. */
  ehegattengehaltMitarbeiterId?: number | null;
  /** Nur lesend: „Vorname Nachname“ der Person. */
  ehegattengehaltMitarbeiterName?: string | null;
  /** Bar aus der Kasse oder per Überweisung vom Bankkonto. */
  ehegattengehaltZahlweg?: EhegattengehaltZahlweg | null;
  privateinlageSachkontoId?: number | null;
  datevBeraternummer?: string | null;
  datevMandantennummer?: string | null;
  wirtschaftsjahrBeginnMonat?: number | null;
  kassenkontoNummer?: string | null;
  bankkontoNummer?: string | null;
}

export interface KassenBewegung {
  belegId: number;
  datum: string;
  kategorie: BelegKategorie;
  beschreibung?: string | null;
  lieferantName?: string | null;
  betrag: number;
  saldoNachher: number;
  // Festschreibung: dauerhafte Belegnummer aus dem Monatsabschluss.
  // null = der Monat ist noch offen, die Buchung hat noch keine feste Nummer.
  laufendeNummer?: number | null;
  festgeschrieben?: boolean | null;
  sachkontoNummer?: string | null;
  sachkontoBezeichnung?: string | null;
  zahlungsart?: string | null;
  mwstSatz?: number | null;
  mwstBetrag?: number | null;
  // Storno-Verweise: die eine Zeile hebt die andere auf.
  stornoFuerBelegId?: number | null;
  storniertDurchBelegId?: number | null;
}

export interface Kassenbuch {
  saldoStart: number;
  saldoEnde: number;
  summeEinnahmen: number;
  summeAusgaben: number;
  summePrivatentnahmen: number;
  summePrivateinlagen: number;
  bewegungen: KassenBewegung[];
  /** "JJJJ-MM" des zuletzt abgeschlossenen Monats, oder null. */
  letzterAbschluss?: string | null;
  /** Wie viele Bewegungen im Zeitraum noch änderbar sind. */
  offeneBewegungen?: number;
}
