export interface Position {
    id: number
    beschreibung: string
    menge: number | null
    einheit: string | null
    einzelpreis: number | null
    betragNetto: number | null
    betragBrutto: number | null
    mwstSatz: number | null
    istFuerFirma: boolean
}

export interface BelegPositionen {
    kiAnalyseStatus: 'PENDING' | 'LAEUFT' | 'DONE' | 'FAILED'
    belegNummer: string | null
    positionen: Position[]
}

/** Netto und brutto einer Position. Steht nur eines auf dem Bon, wird das andere über den Steuersatz ergänzt. */
function betraege({ betragNetto, betragBrutto, mwstSatz }: Position): { netto: number; brutto: number } {
    const faktor = 1 + (mwstSatz ?? 0) / 100
    const brutto = betragBrutto ?? (betragNetto ?? 0) * faktor
    return { brutto, netto: betragNetto ?? brutto / faktor }
}

/** Summen der angehakten Positionen für die Anzeige. Verbindlich rechnet der Server nach dem Speichern. */
export function summen(positionen: Position[], gewaehlt: ReadonlySet<number>) {
    let netto = 0
    let brutto = 0
    const steuer = new Map<number, number>()
    for (const position of positionen) {
        if (!gewaehlt.has(position.id)) continue
        const b = betraege(position)
        const satz = position.mwstSatz ?? 0
        netto += b.netto
        brutto += b.brutto
        steuer.set(satz, (steuer.get(satz) ?? 0) + b.brutto - b.netto)
    }
    return { netto, brutto, mwst: brutto - netto, jeSatz: [...steuer] }
}
