/** Ein Kunde, wie `/api/kunden` ihn für die Handy-App liefert. */
export interface Kunde {
    id: number
    name: string
    kundennummer?: string
    /** Schreibweise des Servers. */
    ansprechspartner?: string
    strasse?: string
    plz?: string
    ort?: string
    telefon?: string
    mobiltelefon?: string
    email?: string
}
