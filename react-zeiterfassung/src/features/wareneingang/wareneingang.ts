/** Datenformen des Wareneingangs, wie sie der Server schickt (docs/WARENEINGANG.md). */

export interface WareneingangStand {
    erweitert: boolean
    darfKontrollieren: boolean
    /** Nicht kontrollierte Lieferungen der letzten 60 Tage. */
    offen: number
}

export interface Lieferung {
    id: number
    lieferantName: string
    nummer: string | null
    datum: string | null
    eingegangenAm: string
    ausEmail: boolean
}

export interface LieferungsSeite {
    eintraege: Lieferung[]
    gesamt: number
}

export type PositionsHinweis =
    | 'FEHLT_AUF_LIEFERSCHEIN'
    | 'MEHR_ALS_BESTELLT'
    | 'NICHT_BESTELLT'
    | 'EINHEIT_PRUEFEN'
    | 'UNSICHER'
    | 'NOCH_OFFEN'

export interface Position {
    schluessel: string
    bezeichnung: string
    artikelnummer: string | null
    werkstoff: string | null
    abmessung: string | null
    charge: string | null
    einheit: string | null
    bestellt: number | null
    bestelltEinheit: string | null
    lautLieferschein: number | null
    /** Summe aus früheren Lieferscheinen zur selben Bestellung. */
    schonGeliefert: number | null
    hinweis: PositionsHinweis | null
}

export interface Kontrolle {
    id: number
    am: string
    von: string
    ergebnis: 'PASST' | 'MANGEL'
    reklamationId: number | null
}

export interface LieferungDetail {
    lieferung: Lieferung
    bestellung: { nummer: string | null; datum: string | null } | null
    positionen: Position[]
    /** Prüfwert über die gezeigten Positionen. Geht unverändert mit der Kontrolle zurück. */
    stand: string
    /** Die KI liest die Positionen gerade im Hintergrund nach. */
    positionenWerdenGelesen: boolean
    /** Gesetzt, wenn die Lieferung schon kontrolliert ist. */
    kontrolle: Kontrolle | null
}

export type Mangel = 'MENGE_FALSCH' | 'FALSCHE_WARE' | 'BESCHAEDIGT'

export interface KontrollPosition {
    /** `null` = vom Mitarbeiter ergänzt. */
    schluessel: string | null
    bezeichnung: string | null
    einheit: string | null
    lautLieferschein: number | null
    angekommen: number | null
    mangel: Mangel | null
    bemerkung: string | null
}

/** Körper von `POST …/kontrolle`: nur abweichende, berichtigte und ergänzte Positionen. */
export interface KontrollEingabe {
    vorgangId: string
    /** `LieferungDetail.stand`, auf den sich die Eingabe bezieht. */
    stand: string
    positionen: KontrollPosition[]
}

export interface KontrolleErgebnis {
    kontrolle: Kontrolle
    positionen: { eingabeIndex: number; id: number }[]
}
