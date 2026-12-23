/** Für welche Nummern eine Regel gilt. */
export type NummernBereich = 'AUFTRAG' | 'DOKUMENT' | 'ANFRAGE';

export interface DokumentPraefix {
    typ: string;
    bezeichnung: string;
    praefix: string;
}

/** Regel eines Bereichs, wie der Server sie liefert und annimmt (`/api/settings/nummern`). */
export interface NummernRegel {
    bereich: NummernBereich;
    /** STANDARD: Aufträge wie bisher, Anfragen ohne eigene Nummer. */
    format: 'STANDARD' | 'MUSTER';
    muster: string;
    praefix: string;
    suffix: string;
    zaehltNeu: 'NIE' | 'JAHR' | 'MONAT';
    zaehltJe: 'BETRIEB' | 'KUNDE';
    /** Womit die laufende Zahl in jedem neuen Zeitraum beginnt. */
    ersteZahl: 0 | 1;
    /** In der Anfrage an den Server heißt null „nicht ändern“. */
    naechsteNummer: number | null;
    folgedokumenteUebernehmen: boolean;
    dokumentPraefixe: DokumentPraefix[];
    version: number;
}

export interface NummernVorschau {
    gueltig: boolean;
    meldung: string | null;
    naechsteNummer: number | null;
    zaehlerErklaerung: string | null;
    beispiele: { bezeichnung: string; nummer: string }[];
}

export interface NummernProtokollEintrag {
    id: number;
    zeitpunkt: string;
    benutzer: string | null;
    bereich: NummernBereich;
    beschreibung: string;
}

export const BEREICH_NAMEN: Record<NummernBereich, string> = {
    AUFTRAG: 'Aufträge',
    DOKUMENT: 'Dokumente',
    ANFRAGE: 'Anfragen',
};
