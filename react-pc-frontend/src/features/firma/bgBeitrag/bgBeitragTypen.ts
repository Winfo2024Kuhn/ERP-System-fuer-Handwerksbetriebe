// Antworttypen der BG-Beiträge unter Firma → Unfallversicherung (`/api/firma/bg-beitraege`, `/api/firma/bg-bescheide`).
// Seiten kommen als `ListenSeite<…>` über `holeSeite`, der Satz für die Kalkulation als `BgSatzInfo` (`lib/bgSatz.ts`).

/** Ein eingetragener Beitragsbescheid der Berufsgenossenschaft. */
export interface BgBescheid {
    id: number;
    jahr: number;
    beitrag: number;
    lohnsumme: number;
    satzProzent: number;
    pdfName: string | null;
    eingetragenAm: string;
    geaendertAm: string;
    /** Wer den Bescheid zuletzt eingetragen oder korrigiert hat; `null` bei Altbestand. */
    geaendertVon: string | null;
    anzahlFassungen: number;
}

/** Eine Zeile der Tabelle „Beiträge je Jahr“. */
export interface BgJahr {
    jahr: number;
    /** Bruttolöhne aller Lohnabrechnungen des Jahres, 0 ohne Abrechnung. */
    lohnsummeErp: number;
    /** Satz, der ohne Bescheid dieses Jahres gelten würde. */
    hochgerechnetProzent: number;
    hochgerechnetBeitrag: number;
    bescheid: BgBescheid | null;
}

/** Stand eines Bescheids vor einer Korrektur. */
export interface BgFassung {
    id: number;
    jahr: number;
    beitrag: number;
    lohnsumme: number;
    satzProzent: number;
    pdfName: string | null;
    ersetztAm: string;
    /** Name des Benutzers, der korrigiert hat; `null` bei alten Einträgen ohne Namen. */
    ersetztVon: string | null;
}

/** Antwort der KI auf „Mit KI auslesen“; speichert nichts, fehlende Werte sind `null`. */
export interface BgVorschlag {
    kiVerfuegbar: boolean;
    jahr: number | null;
    beitrag: number | null;
    lohnsumme: number | null;
    hinweis: string | null;
}

/** Felder des Dialogs, die die KI füllen kann. */
export type BgFeld = 'jahr' | 'beitrag' | 'lohnsumme';

/** Eingaben im Dialog „BG-Bescheid eintragen/korrigieren“ als Text (Dezimalkomma). */
export type BgWerte = Record<BgFeld, string>;

/** Jahre je Seite in der Tabelle „Beiträge je Jahr“. */
export const BG_SEITEN_GROESSE = 10;
