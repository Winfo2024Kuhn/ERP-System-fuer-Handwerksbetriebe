/**
 * Spiegel des `VerrechnungslohnErgebnisDto` (siehe docs/stundensatz-rechner-api.md).
 * Der Server rechnet alles; die Seite zeigt nur an und schickt Eingaben zurück.
 */

import type { BgSatzInfo } from '../../lib/bgSatz';

export type Modus = 'RUECKWIRKEND' | 'HOCHRECHNUNG';

export type LohnQuelle =
    | 'LOHNABRECHNUNG'
    | 'LOHNABRECHNUNG_HOCHGERECHNET'
    | 'KALKULATORISCH'
    | 'STUNDENLOHN_HOCHRECHNUNG'
    | 'STAMMSTUNDENLOHN'
    | 'FESTER_MONATSLOHN'
    | 'MINIJOB_GRENZE';

/**
 * Quellen mit bekanntem Betrag (fester Lohn, Grenze, echte Abrechnungen hochgerechnet):
 * nie als geschätzt markiert, auch wenn `bruttoIstDefault` gesetzt wäre.
 */
export const NIE_GESCHAETZTE_LOHN_QUELLEN: readonly LohnQuelle[] = ['FESTER_MONATSLOHN', 'MINIJOB_GRENZE', 'LOHNABRECHNUNG_HOCHGERECHNET'];

export interface LohnZeile {
    mitarbeiterId: number;
    name: string;
    istGeschaeftsfuehrer: boolean;
    beschaeftigungsart: string;
    bruttoJahr: number;
    agAnteilSv: number;
    bgBeitrag: number;
    geldwerterVorteilJahr: number;
    gesamtkosten: number;
    quelle: LohnQuelle;
    bruttoIstDefault: boolean;
    /** Anzahl der Lohnabrechnungen bei `LOHNABRECHNUNG_HOCHGERECHNET`, sonst 0. */
    lohnabrechnungenMonate: number;
}

export interface StundenZeile {
    mitarbeiterId: number;
    name: string;
    istGeschaeftsfuehrer: boolean;
    sollstunden: number;
    urlaubsstunden: number;
    krankheitsstunden: number;
    interneStunden: number;
    feiertagsstunden: number;
    verkaeuflicheStunden: number;
    urlaubIstDefault: boolean;
    krankheitIstDefault: boolean;
    interneIstDefault: boolean;
    sollIstDefault: boolean;
    /** Tage einer Langzeitkrankmeldung, die aus Jahressoll und Lohnkosten herausgerechnet sind. */
    ausgeklammerteTage: number;
    /** Arbeitet nur im Büro: zählt mit 0 verkaufbaren Stunden, der Lohn zählt trotzdem. */
    keineVerkaufbarenStunden: boolean;
    /** Nur beim Geschäftsführer: eigene Angabe der produktiven Stunden pro Woche, sonst `null`. */
    produktiveStundenProWoche: number | null;
    /** `true` = verkaufbare Stunden kommen aus der Wochenangabe (Regel 11). */
    stundenAusWochenangabe: boolean;
    /**
     * Woher der interne Anteil kommt (Regel 12): eigene Zeitbuchungen (ab 20 Std.),
     * eingestellte Quote, oder gar keiner (Geschäftsführer mit Wochenangabe, nur Büro).
     */
    interneQuelle: InterneQuelle;
    /** Interner Anteil in Prozent, eine Nachkommastelle; bei `KEINE` 0. */
    interneAnteilProzent: number;
}

export type InterneQuelle = 'ZEITBUCHUNGEN' | 'STANDARD' | 'KEINE';

export type LueckenArt =
    | 'ARBEITSZEITEN_FEHLEN'
    | 'LOHNABRECHNUNGEN_FEHLEN'
    | 'LOHNABRECHNUNGEN_UNVOLLSTAENDIG'
    | 'ZEITBUCHUNGEN_FEHLEN'
    | 'PRODUKTIVE_STUNDEN_FEHLEN';

export interface DatenLuecke {
    mitarbeiterId: number;
    mitarbeiterName: string;
    problem: string;
    art: LueckenArt | null;
}

export type GemeinkostenQuelle = 'BWA' | 'BELEGE';
export type BwaLeseQuelle = 'LOKAL' | 'KI' | 'HAND';

export interface BwaStand {
    bwaId: number;
    jahr: number;
    monat: number | null;
    anzahlMonate: number;
    hochgerechnet: boolean;
    faktor: number;
    leseQuelle: BwaLeseQuelle | null;
}

export interface GemeinkostenZeile {
    /** `BWA:<KOSTENGRUPPE>` oder `KS:<kostenstelleId>`. */
    schluessel: string;
    bezeichnung: string;
    betragAutomatisch: number;
    betragEigen: number | null;
    betrag: number;
    /** `BWA_VORJAHR`: Abschreibung aus dem Jahresabschluss des Vorjahres übernommen; `FESTE_KOSTEN`: weder BWA noch eigener Wert, Jahressumme der festen Kosten. */
    quelle: 'BWA' | 'BWA_VORJAHR' | 'BELEGE' | 'EIGEN' | 'FESTE_KOSTEN';
    gestreckt: boolean;
    fehltVermutlich: boolean;
}

export interface Zusatzkosten {
    id: number;
    bezeichnung: string;
    betragJahr: number;
}

export interface Einstellungen {
    interneQuoteProzent: number;
    gewinnProzent: number;
    wagnisProzent: number;
    gespeichert: boolean;
}

export interface Abteilung {
    abteilungId: number;
    name: string;
    aufschlagEuro: number;
}

export interface StundensatzErgebnis {
    jahr: number;
    modus: Modus;
    lohnzeilen: LohnZeile[];
    stundenzeilen: StundenZeile[];
    datenLuecken: DatenLuecke[];
    gemeinkostenQuelle: GemeinkostenQuelle;
    bwaStand: BwaStand | null;
    gemeinkostenZeilen: GemeinkostenZeile[];
    /** BWA-Modus: Abschreibung ist 0 und es gibt keinen Vorjahreswert und keinen eigenen Betrag. */
    abschreibungFehlt: boolean;
    belegeVergleichSumme: number;
    zusatzkosten: Zusatzkosten[];
    lohnsummeGesamt: number;
    verkaeuflicheStundenGesamt: number;
    gemeinkostenGesamt: number;
    zusatzkostenGesamt: number;
    selbstkostenProStunde: number;
    einstellungen: Einstellungen;
    abteilungen: Abteilung[];
    wagnisEuroProStunde: number;
    gewinnEuroProStunde: number;
    verkaufspreisProStunde: number;
    /** Regel 13: aktuelle Sätze der Arbeitsgänge gegen den Vorschlag, zu niedrige zuerst (Server sortiert). */
    satzVergleich: SatzVergleichZeile[];
    anzahlZuNiedrig: number;
    /** BG-Satz des gerechneten Jahres mit Herkunft (Bescheid, eigener Satz, Gewerk); fehlt bei älteren Servern. */
    bgSatz?: BgSatzInfo | null;
}

/** Ein Arbeitsgang im Vergleich „aktueller Satz gegen Vorschlag“ (Regel 13). */
export interface SatzVergleichZeile {
    arbeitsgangId: number;
    bezeichnung: string;
    abteilungId: number | null;
    abteilungName: string | null;
    /** Satz für das Jahr; `null` = noch keiner. */
    aktuellerSatz: number | null;
    /** Jahr, aus dem der geltende Satz stammt (früheres Jahr möglich); `null` = es gibt keinen. */
    satzAusJahr: number | null;
    /** Verkaufspreis plus Aufschlag der Abteilung. */
    vorschlag: number;
    /** Vorschlag minus aktueller Satz; `null` ohne aktuellen Satz. */
    differenzEuro: number | null;
    differenzProzent: number | null;
    zuNiedrig: boolean;
}

/** Body von `PUT /api/verrechnungslohn/{jahr}/einstellungen`. */
export interface EinstellungenAnfrage {
    interneQuoteProzent: number;
    gewinnProzent: number;
    wagnisProzent: number;
    abteilungAufschlaege: { abteilungId: number; aufschlagEuro: number }[];
}

/** Body für Zusatzkosten anlegen und ändern. */
export interface ZusatzkostenAnfrage {
    bezeichnung: string;
    betragJahr: number;
}

/** Antwort von `POST /api/verrechnungslohn/uebernehmen`. */
export interface UebernahmeErgebnis {
    aktualisierteArbeitsgaenge: number;
    jahr: number;
    satz: number;
}
