/** Feste deutsche Namen der Projektarten, falls der Server keinen Anzeigenamen mitschickt. */
const TEXTE: Record<string, string> = {
    PAUSCHAL: 'Pauschal',
    REGIE: 'Regie',
    INTERN: 'Intern',
    GARANTIE: 'Garantie',
}

/**
 * Farben je Projektart: Pauschal als einzige Rose-Fläche, Regie und Intern
 * neutral, Garantie Amber, weil sie auf Nacharbeit hinweist.
 */
const KLASSEN: Record<string, string> = {
    PAUSCHAL: 'bg-rose-50 text-rose-700',
    REGIE: 'bg-slate-200 text-slate-800',
    INTERN: 'bg-slate-100 text-slate-600',
    GARANTIE: 'bg-amber-100 text-amber-700',
}

const UNBEKANNT = 'bg-slate-100 text-slate-600'

/** Anzeigename vom Server, sonst der feste deutsche Name, sonst der Rohwert. */
export function projektArtText(art: string, anzeigeName?: string | null): string {
    return anzeigeName || TEXTE[art] || art
}

export function projektArtKlassen(art: string): string {
    return KLASSEN[art] ?? UNBEKANNT
}
