import type { AbwesenheitArt } from './kalenderArten';

/** Teilnehmer eines Termins, wie ihn `/api/kalender` liefert. */
export interface Teilnehmer {
    id: number;
    name: string;
}

/** Termin, wie ihn `/api/kalender?von&bis` liefert. */
export interface Termin {
    id: number;
    titel: string;
    beschreibung: string | null;
    datum: string;
    startZeit: string | null;
    endeZeit: string | null;
    ganztaegig: boolean;
    farbe: string | null;
    projektId: number | null;
    projektName: string | null;
    kundeId: number | null;
    kundeName: string | null;
    lieferantId: number | null;
    lieferantName: string | null;
    anfrageId: number | null;
    anfrageBetreff: string | null;
    erstellerId: number | null;
    erstellerName: string | null;
    teilnehmer: Teilnehmer[];
    /** Vom Server: darf der angemeldete Benutzer den Termin ändern und löschen? */
    darfBearbeiten?: boolean;
    /** `ANFRAGE_FRIST` = Rückmelde-Termin zu einer Website-Anfrage; fehlt bei älterem Server. */
    art?: string;
    /** Wann der Rückmelde-Termin als erledigt markiert wurde, sonst `null`. */
    erledigtAm?: string | null;
    /**
     * Nur bei `ANFRAGE_FRIST`: Tag, an dem die Anfrage eingegangen ist (`YYYY-MM-DD`). Ist die Anfrage
     * zum Projekt geworden, sind `anfrageId` und dieses Feld `null`, dafür `projektId`/`projektName` gesetzt.
     */
    anfrageEingangAm?: string | null;
}

/** Geburtstag, wie ihn `/api/kalender/geburtstage?von&bis` liefert. Kein Alter, kein Geburtsjahr. */
export interface Geburtstag {
    /** Tag im abgefragten Zeitraum, an dem gefeiert wird. */
    datum: string;
    art: 'MITARBEITER' | 'KUNDE' | 'KUNDE_ANSPRECHPARTNER' | 'LIEFERANT_ANSPRECHPARTNER';
    name: string;
    firma: string | null;
    mitarbeiterId: number | null;
    kundeId: number | null;
    lieferantId: number | null;
}

/** Aktiver Mitarbeiter für die Teilnehmer-Auswahl (`/api/mitarbeiter`). */
export interface MitarbeiterKurz {
    id: number;
    vorname: string;
    nachname: string;
    aktiv: boolean;
}

/** Status eines Urlaubsantrags (`Urlaubsantrag.Status` im Backend). */
export type AntragStatus = 'OFFEN' | 'GENEHMIGT' | 'ABGELEHNT' | 'STORNIERT';

/**
 * Ein Abwesenheitstag, wie ihn `/api/abwesenheit/team?von&bis` liefert.
 * `zeitraumVon`/`zeitraumBis` beschreiben den ganzen zusammenhängenden Block
 * und dürfen über den abgefragten Zeitraum hinausreichen.
 */
export interface TeamAbwesenheit {
    id: number;
    datum: string;
    typ: string;
    stunden: number;
    mitarbeiterId: number;
    mitarbeiterName: string;
    zeitraumVon?: string | null;
    zeitraumBis?: string | null;
    tageImBlock?: number | null;
    urlaubsantragId?: number | null;
    antragStatus?: string | null;
    /** Bei „ABWESEND“ immer leer (Grund nicht sichtbar). */
    notiz?: string | null;
}

/** Feiertag, wie ihn `/api/zeiterfassung/feiertage?jahr=` liefert. */
export interface Feiertag {
    datum: string;
    bezeichnung: string;
    halbTag?: boolean;
}

/** Mehrere Abwesenheitstage derselben Person, als ein durchgehender Balken. */
export interface AbwesenheitBlock {
    key: string;
    art: AbwesenheitArt;
    mitarbeiterId: number;
    mitarbeiterName: string;
    von: string;
    bis: string;
    /** Anzahl Abwesenheitstage im Block (ohne Wochenenden und Feiertage). */
    tage: number;
    urlaubsantragId: number | null;
    antragStatus: string | null;
    notiz: string | null;
}

/** Was das Seitenpanel zeigt: jede Art mit ihren eigenen Daten. */
export type DetailEintrag =
    | { art: 'TERMIN'; termin: Termin }
    | { art: 'ANFRAGE_FRIST'; termin: Termin }
    | { art: 'GEBURTSTAG'; geburtstag: Geburtstag }
    | { art: AbwesenheitArt; block: AbwesenheitBlock }
    | { art: 'FEIERTAG'; feiertag: Feiertag };
