/** Antworten von `/api/werkstoffzeugnisse` (Vertrag: docs/WERKSTOFFZEUGNISSE.md). */

export interface PositionRef {
    positionId: number;
    dokumentId: number;
    dokumentTyp: 'LIEFERSCHEIN' | 'RECHNUNG';
    dokumentNummer: string | null;
    positionNr: number;
    bezeichnung: string;
    artikelnummer: string | null;
    werkstoff: string | null;
    abmessung: string | null;
    charge: string | null;
    menge: number | null;
    einheit: string | null;
}

export interface Zuordnung {
    /** `KEINE` = von Hand entschieden, dass die Zeile zu keiner Position gehört. */
    stand: 'ZUGEORDNET' | 'VORSCHLAG' | 'OFFEN' | 'KEINE';
    herkunft: 'AUTOMATISCH' | 'HAND' | null;
    von: string | null;
    am: string | null;
    positionen: PositionRef[];
    vorschlaege: PositionRef[];
}

/** Ein Erzeugnis im Zeugnis, z. B. „Flachstahl 50x5“ mit seiner Charge. */
export interface Zeile {
    id: number;
    bezeichnung: string;
    werkstoff: string | null;
    charge: string | null;
    abmessung: string | null;
    artikelnummer: string | null;
    menge: number | null;
    einheit: string | null;
    /** Von Hand eingetragen: lässt sich ändern und löschen. */
    vonHand: boolean;
    /** Teil ohne Material: trägt nur dessen Namen, damit er sich trotzdem zuordnen lässt. */
    platzhalter: boolean;
    zuordnung: Zuordnung;
}

/** Ein einzelnes Zeugnis innerhalb der PDF. */
export interface Teil {
    id: number;
    nr: number;
    /** „1-2,4“; `null` = die ganze Datei. */
    seiten: string | null;
    bezeichnung: string;
    /** Art des Zeugnisses, z. B. „3.1“. */
    art: string | null;
    unsicher: boolean;
    pdfUrl: string;
    zeilen: Zeile[];
}

export interface Zeugnis {
    dokumentId: number;
    version: number;
    /** `null` bei einem Foto. */
    seitenGesamt: number | null;
    stand: 'WIRD_GELESEN' | 'GANZ' | 'AUFGETEILT' | 'PRUEFEN' | 'NICHT_GELESEN';
    vonHand: boolean;
    bearbeitetVon: string | null;
    bearbeitetAm: string | null;
    aufteilbar: boolean;
    nichtAufteilbarGrund: string | null;
    offeneSeiten: number[];
    originalUrl: string;
    darfBearbeiten: boolean;
    teile: Teil[];
}

/** Material von Hand eintragen oder ändern. */
export type MaterialAnfrage = Pick<Zeile, 'bezeichnung' | 'werkstoff' | 'charge' | 'abmessung' | 'artikelnummer' | 'menge' | 'einheit'>;

export interface AufteilungAnfrage {
    version: number;
    teile: { id: number | null; seiten: string; bezeichnung: string; art: string | null; zeilenIds: number[] }[];
}

interface BelegRef {
    id: number;
    nummer: string | null;
}

export interface ProjektZeugnis {
    teilId: number;
    dokumentId: number;
    material: string;
    werkstoff: string | null;
    charge: string | null;
    abmessung: string | null;
    art: string | null;
    lieferantId: number;
    lieferantName: string;
    lieferschein: BelegRef | null;
    rechnung: BelegRef | null;
    datum: string | null;
    vonHandHinzugefuegt: boolean;
    hinzugefuegtVon: string | null;
    hinzugefuegtAm: string | null;
    pdfUrl: string;
}

export interface OffenerVorschlag {
    dokumentId: number;
    lieferantId: number;
    lieferantName: string;
    zeile: Zeile;
}

export interface PositionOhneZeugnis {
    position: PositionRef;
    lieferantName: string;
}

export interface Suchtreffer {
    zeugnis: ProjektZeugnis;
    schonImProjekt: boolean;
}
