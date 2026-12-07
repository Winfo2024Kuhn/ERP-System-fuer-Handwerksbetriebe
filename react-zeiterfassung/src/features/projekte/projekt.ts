/** Ein Projekt (Auftrag), wie `/api/zeiterfassung/projekte` es für die Handy-App liefert. */
export interface Projekt {
    id: number
    name: string
    projektNummer: string
    kundenName: string
    kundenOrt?: string
    kundenStrasse?: string
    kundenPlz?: string
    kundenTelefon?: string
    kundenMobil?: string
    ansprechpartner?: string
    kundennummer?: string
    status?: string
    bezahlt?: boolean
    abgeschlossen?: boolean
    projektArt?: 'PAUSCHAL' | 'REGIE' | 'INTERN' | 'GARANTIE'
    // Projektadresse (Bauvorhaben-Adresse)
    projektStrasse?: string
    projektPlz?: string
    projektOrt?: string
}
