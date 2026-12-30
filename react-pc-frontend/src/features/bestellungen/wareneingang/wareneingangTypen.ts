/** Antworten des Servers zum Wareneingang im Büro (Vertrag: docs/WARENEINGANG_BUERO.md). */

export type LieferungStand = 'REKLAMATION_OFFEN' | 'NICHT_KONTROLLIERT' | 'GEKLAERT' | 'TEILLIEFERUNG' | 'IN_ORDNUNG';
export type Mangel = 'MENGE_FALSCH' | 'FALSCHE_WARE' | 'BESCHAEDIGT';
export type KlaerungErgebnis = 'NACHGELIEFERT' | 'GUTSCHRIFT' | 'SO_BEHALTEN';

/** Eine Lieferung in der Liste. */
export interface LieferungsZeile {
    id: number;
    lieferantId: number;
    lieferantName: string;
    nummer: string | null;
    datum: string | null;
    eingegangenAm: string;
    stand: LieferungStand;
    kontrolliertAm: string | null;
    kontrolliertVon: string | null;
    projekte: { id: number; name: string }[];
    anzahlFotos: number;
}

/** Dieselbe Lieferung im Nachweis. `stand` ist `null`, wenn niemand kontrolliert hat und die Kontrolle ausgeschaltet ist. */
export type NachweisLieferung = Omit<LieferungsZeile, 'stand'> & { stand: LieferungStand | null };

export interface NachweisPosition {
    /** `null`, solange niemand kontrolliert hat. */
    id: number | null;
    bezeichnung: string;
    artikelnummer: string | null;
    werkstoff: string | null;
    abmessung: string | null;
    charge: string | null;
    bestellt: number | null;
    bestelltEinheit: string | null;
    /** Was andere Lieferscheine derselben Bestellung gebracht haben. `null` bei alten Kontrollen: dann kein Vergleich mit der Bestellung. */
    schonGeliefert: number | null;
    lautLieferschein: number | null;
    angekommen: number | null;
    einheit: string | null;
    hinweis: string | null;
    mangel: Mangel | null;
    /** Der Mangel gehört zur offenen Reklamation. `false` ohne Mangel oder wenn er schon geklärt ist. */
    mangelOffen: boolean;
    bemerkung: string | null;
}

export interface NachweisFoto {
    id: number;
    /** `null`: gehört zur ganzen Lieferung. */
    positionId: number | null;
    url: string;
    vorschauUrl: string;
}

export interface NachweisDokument {
    id: number;
    typ: string;
    nummer: string | null;
    datum: string | null;
    pdfUrl: string | null;
    /** Nur bei Rechnungen gesetzt, sonst `null`. */
    zurueckgestellt: boolean | null;
    /** Zurückgestellt und durch das Klären dieser Lieferung wieder frei. */
    freiNachKlaerung: boolean | null;
    /** Warum zurückgestellt, sonst `null`. */
    zurueckgestelltGrund: ZurueckgestelltGrund | null;
}

export interface ZurueckgestelltGrund {
    /** Fertiger Satz für die Anzeige. */
    text: string;
    /** An dieser Lieferung hängt es, das kann auch eine andere sein als die geöffnete. */
    lieferungId: number;
    grund: 'REKLAMATION_OFFEN' | 'WARE_FEHLT';
}

export interface VerlaufEintrag {
    id: number;
    am: string;
    /** Name, oder „Automatisch“, wenn es das Programm selbst war. */
    von: string;
    /** Kann später mehr Werte bekommen, die Anzeige kommt mit unbekannten zurecht. */
    art: 'KONTROLLIERT' | 'BERICHTIGT' | 'GEKLAERT' | 'REKLAMATION' | 'FOTO' | 'UMGEZOGEN';
    text: string;
}

export interface Kontrolle {
    id: number;
    version: number;
    am: string;
    von: string;
    ergebnis: 'PASST' | 'MANGEL';
    reklamation: { id: number; status: string; beschreibung: string | null } | null;
    /** Nur gesetzt, solange die Reklamation geschlossen ist. */
    klaerung: { ergebnis: KlaerungErgebnis; am: string; von: string; bemerkung: string | null } | null;
}

/** Alles zu einer Lieferung. */
export interface Nachweis {
    lieferung: NachweisLieferung;
    bestellung: { nummer: string | null; datum: string | null } | null;
    kontrolle: Kontrolle | null;
    positionen: NachweisPosition[];
    fotos: NachweisFoto[];
    dokumente: NachweisDokument[];
    /** Die neuesten Einträge, höchstens eine Seite. */
    verlauf: VerlaufEintrag[];
    /** So viele Einträge gibt es insgesamt. */
    verlaufGesamt: number;
    darfBearbeiten: boolean;
    /** Nur die Positionen des angefragten Projekts. */
    nurTeil: boolean;
}

/** Eine geänderte Position beim Berichtigen, immer mit allen drei Feldern. */
export interface PositionsBerichtigung {
    id: number;
    angekommen: number | null;
    mangel: Mangel | null;
    bemerkung: string | null;
}
