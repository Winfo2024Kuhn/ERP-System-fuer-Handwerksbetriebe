/**
 * BWA vom Steuerberater: Spiegel von `BwaUploadDto` und `BwaPositionDto`
 * (siehe docs/stundensatz-rechner-api.md, Abschnitt „BWA“).
 */

export type BwaDokumentArt = 'SUMMEN_SALDEN' | 'AUSWERTUNG' | 'UNBEKANNT';
export type BwaLeseStatus = 'GELESEN' | 'NICHT_GELESEN';
export type BwaZeilenQuelle = 'LOKAL' | 'KI' | 'HAND';
export type BwaHerkunft = 'EMAIL' | 'HOCHGELADEN' | 'HAND';

export type BwaKostengruppe =
    | 'RAUM'
    | 'VERSICHERUNG_BEITRAG'
    | 'FAHRZEUG'
    | 'WERBUNG'
    | 'REISE'
    | 'INSTANDHALTUNG_WERKZEUG'
    | 'BUERO_TELEFON'
    | 'BERATUNG'
    | 'ABSCHREIBUNG'
    | 'ZINSEN_BANK'
    | 'SONSTIGES';

export interface BwaPosition {
    id: number;
    kontonummer: string;
    bezeichnung: string;
    betragMonat: number | null;
    betragKumuliert: number | null;
    kostengruppe: BwaKostengruppe;
    kostengruppeName: string;
    quelle: BwaZeilenQuelle;
    manuellGeaendert: boolean;
}

export interface Bwa {
    id: number;
    jahr: number;
    monat: number | null;
    typ: 'MONATLICH' | 'JAEHRLICH';
    dokumentArt: BwaDokumentArt;
    zaehltFuerStundensatz: boolean;
    leseStatus: BwaLeseStatus;
    leseQuelle: BwaZeilenQuelle | null;
    kontenrahmen: 'SKR03' | 'SKR04' | 'UNBEKANNT';
    originalDateiname: string | null;
    pdfUrl: string | null;
    uploadDatum: string;
    herkunft: BwaHerkunft;
    steuerberaterName: string | null;
    summeKosten: number;
    anzahlZeilen: number;
    positionen: BwaPosition[];
}

/** Body für Zeile anlegen und ändern. */
export interface BwaPositionAnfrage {
    kontonummer: string;
    bezeichnung: string;
    betragMonat: number | null;
    betragKumuliert: number | null;
    kostengruppe: BwaKostengruppe;
}

/** Body von `PUT /api/bwa/{id}`. */
export interface BwaKopfAnfrage {
    jahr: number;
    monat: number | null;
    dokumentArt: BwaDokumentArt;
}
