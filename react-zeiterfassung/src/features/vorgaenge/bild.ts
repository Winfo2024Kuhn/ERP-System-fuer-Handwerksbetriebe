/** Ein Bild an einem Projekt oder einer Anfrage, wie die Galerie es anzeigt. */
export interface Bild {
    id: number
    name: string
    url: string
    thumbnailUrl?: string
    uploadDatum?: string
    uploadedByVorname?: string
    uploadedByNachname?: string
}

/** Ein ausgewähltes, noch nicht hochgeladenes Foto mit Vorschau-Adresse. */
export interface VorgemerktesFoto {
    file: File
    url: string
    /** Grund, warum dieses Foto nicht hochgeladen werden konnte */
    fehler?: string
}

/** Zeile unter einer Bildkachel: Datum und Kürzel dessen, der es hochgeladen hat. */
export function bildUnterschrift(bild: Bild): { datum: string; von: string | null } {
    const datum = bild.uploadDatum
        ? new Date(bild.uploadDatum).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
        : ''
    const { uploadedByVorname: vorname, uploadedByNachname: nachname } = bild
    const von = vorname || nachname ? `${vorname?.charAt(0) ?? ''}. ${nachname ?? ''}` : null
    return { datum, von }
}
