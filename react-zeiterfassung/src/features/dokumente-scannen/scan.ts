/** Stand eines Scans, berechnet vom Server. */
export type ScanStand =
    | 'WIRD_GELESEN'
    | 'NICHT_ERLAUBT'
    | 'GEPRUEFT'
    | 'POSITIONEN_OFFEN'
    | 'ART_OFFEN'
    | 'LIEFERANT_OFFEN'
    | 'FERTIG'

export type ScanAufteilung = 'VOLLSTAENDIG' | 'TEILWEISE'

export interface ScanArt {
    typ: string
    name: string
}

export interface ScanRechte {
    darfScannen: boolean
    /** Was der Nutzer als Art wählen darf (aus den Rechten seiner Abteilung). */
    arten: ScanArt[]
    darfAufteilen: boolean
    /** Nicht angenommene Scans, die noch nicht weggetippt sind. */
    nichtAngenommen: number
}

export interface LieferantVorschlag {
    id: number
    name: string
}

export interface Scan {
    id: number
    stand: ScanStand
    uploadDatum: string
    art: string | null
    artName: string | null
    nummer: string | null
    datum: string | null
    lieferantId: number | null
    lieferantName: string | null
    /** So stand der Name auf dem Papier. */
    gelesenerLieferant: string | null
    lieferantVorschlaege: LieferantVorschlag[]
    betragBrutto: number | null
    aufteilung: ScanAufteilung
    /** Nur bei NICHT_ERLAUBT: fertiger Satz vom Server. */
    meldung: string | null
    /** Nur bei NICHT_ERLAUBT: Die Art steht inzwischen in den Rechten, der Scan lässt sich annehmen. */
    nachtraeglichErlaubt: boolean
    /** `false`: Auf dem Papier waren keine einzelnen Positionen zu lesen. */
    positionenGelesen: boolean
    aenderbar: boolean
    hatVorschau: boolean
    /** Die Lieferung zu diesem Lieferschein, solange ihre Ware noch zu kontrollieren ist. */
    lieferungId: number | null
    /** Geht beim Speichern mit, damit niemand unbemerkt eine neuere Fassung überschreibt. */
    version: number
}

export interface ScanSeite {
    eintraege: Scan[]
    hatMehr: boolean
}

/** Kassenbon oder Beleg: gibt es nur mit dem Recht „Belege (Kasse, Bank)“, das alle Arten einschließt. */
export const ART_BELEG = 'BELEG'
const ART_SONSTIG = 'SONSTIG'
const ART_LIEFERSCHEIN = 'LIEFERSCHEIN'

/** Ein Lieferschein ist immer ganz für die Firma, alles andere lässt sich aufteilen. */
export const istAufteilbar = (art: string): boolean => art !== '' && art !== ART_LIEFERSCHEIN

/** Nur Wortformen für die Anzeige. Welche Arten es gibt und erlaubt sind, sagt allein der Server. */
const WORTFORMEN: Record<string, { mehrzahl: string; mitArtikel: string }> = {
    ANGEBOT: { mehrzahl: 'Angebote', mitArtikel: 'ein Angebot' },
    AUFTRAGSBESTAETIGUNG: { mehrzahl: 'Auftragsbestätigungen', mitArtikel: 'eine Auftragsbestätigung' },
    LIEFERSCHEIN: { mehrzahl: 'Lieferscheine', mitArtikel: 'ein Lieferschein' },
    RECHNUNG: { mehrzahl: 'Rechnungen', mitArtikel: 'eine Rechnung' },
    GUTSCHRIFT: { mehrzahl: 'Gutschriften', mitArtikel: 'eine Gutschrift' },
    WERKSTOFFZEUGNIS: { mehrzahl: 'Werkstoffzeugnisse', mitArtikel: 'ein Werkstoffzeugnis' },
    [ART_BELEG]: { mehrzahl: 'Kassenbons und Belege', mitArtikel: 'ein Kassenbon oder Beleg' },
}

const mehrzahl = (art: ScanArt) => WORTFORMEN[art.typ]?.mehrzahl ?? art.name
const darfAlles = (arten: ScanArt[]) => arten.some(a => a.typ === ART_BELEG)

/** Zeile unter dem Seitentitel: was darf ich scannen? */
export function artenSatz(rechte: ScanRechte): string {
    return darfAlles(rechte.arten)
        ? 'Du darfst alle Arten scannen.'
        : `Du darfst scannen: ${rechte.arten.map(mehrzahl).join(', ')}`
}

/** Knappe Fassung für die Kachel auf der Startseite. */
export function artenKurz(arten: ScanArt[]): string {
    if (darfAlles(arten)) return 'Lieferscheine, Rechnungen, Kassenbons'
    const namen = arten.map(mehrzahl)
    if (namen.length > 2) return `${namen[0]}, ${namen[1]} und mehr`
    return namen.join(' und ')
}

/** Ausweg bei falscher Lesung: „Das ist ein Lieferschein“. */
export function artSatz(art: ScanArt): string {
    const wort = WORTFORMEN[art.typ]?.mitArtikel
    return wort ? `Das ist ${wort}` : `Das ist: ${art.name}`
}

export function scanTitel(scan: Scan): string {
    if (!scan.artName) return scan.stand === 'WIRD_GELESEN' ? 'Neuer Scan' : 'Unbekanntes Dokument'
    return scan.nummer ? `${scan.artName} ${scan.nummer}` : scan.artName
}

/** Zugeordneter Lieferant oder, solange keiner zugeordnet ist, klar als Gelesenes der Name vom Papier. */
export function lieferantText(scan: Scan): string | null {
    if (scan.lieferantName) return scan.lieferantName
    return scan.gelesenerLieferant ? `Gelesen: „${scan.gelesenerLieferant}“` : null
}

/** Lieferung, deren Ware jetzt kontrolliert werden kann. Solange das Programm liest, fehlen noch die Positionen. */
export const kontrollierbareLieferung = (scan: Scan): number | null =>
    scan.stand === 'WIRD_GELESEN' ? null : scan.lieferungId ?? null

export interface StandAnzeige {
    /** Nur was Handeln braucht, ist farbig: gelb = ergänzen, rot = nicht angenommen. */
    ton: 'ruhig' | 'gelb' | 'rot'
    text: string
}

const BEIM_LIEFERANTEN = 'Liegt beim Lieferanten'

export function standAnzeige(scan: Scan): StandAnzeige {
    if (scan.stand === 'WIRD_GELESEN') return { ton: 'ruhig', text: 'Gespeichert, wird gelesen …' }
    if (scan.stand === 'NICHT_ERLAUBT') {
        return scan.nachtraeglichErlaubt ? { ton: 'gelb', text: 'Jetzt erlaubt, bitte annehmen' } : { ton: 'rot', text: 'Nicht angenommen' }
    }
    if (scan.stand === 'GEPRUEFT') return { ton: 'ruhig', text: 'Vom Büro geprüft' }
    if (scan.stand === 'FERTIG') {
        const beimLieferanten = scan.lieferantId !== null && scan.art !== ART_BELEG && scan.art !== ART_SONSTIG
        return { ton: 'ruhig', text: beimLieferanten ? BEIM_LIEFERANTEN : 'Fertig, liegt im Büro' }
    }
    if (!scan.aenderbar) return { ton: 'ruhig', text: 'Liegt im Büro' }
    if (scan.stand === 'POSITIONEN_OFFEN') return { ton: 'gelb', text: scan.positionenGelesen ? 'Positionen auswählen' : 'Keine Positionen gelesen' }
    if (scan.stand === 'LIEFERANT_OFFEN') return { ton: 'gelb', text: 'Lieferant auswählen' }
    return { ton: 'gelb', text: 'Was ist das? Bitte auswählen' }
}

/** Schlüssel des Hinweises auf Scans, die den Nutzer brauchen. Die Scan-Seite schließt ihn beim Öffnen. */
export const SCAN_HINWEIS = 'scan-hinweis'

/** Hinweis auf anderen Seiten: Hier ist nichts mehr zu tun. */
export function hinweisFertig(scans: Scan[]): string {
    if (scans.length > 1) return `${scans.length} Scans fertig`
    const [scan] = scans
    const { text } = standAnzeige(scan)
    return text === BEIM_LIEFERANTEN && scan.lieferantName
        ? `${scanTitel(scan)} von ${scan.lieferantName} ist abgelegt.`
        : `${scanTitel(scan)}: ${text}`
}

/** Hinweis auf anderen Seiten: Hier fehlt noch etwas, oder der Scan wurde nicht angenommen. */
export function hinweisBraucht(scans: Scan[]): string {
    if (scans.length > 1) return `${scans.length} Scans brauchen dich noch`
    const [scan] = scans
    return scan.meldung ?? `${scanTitel(scan)}: ${standAnzeige(scan).text}`
}

/** Neue Fassungen ersetzen alte, sortiert wie auf dem Server: neueste zuerst. */
export function mischeScans(alt: Scan[], neu: Scan[]): Scan[] {
    const nachId = new Map(alt.map(s => [s.id, s]))
    for (const s of neu) nachId.set(s.id, s)
    return [...nachId.values()].sort((a, b) => b.id - a.id)
}

/**
 * Erste Seite neu geladen: Was in ihrem Bereich fehlt, gibt es nicht mehr (weggetippt oder vom
 * Büro verworfen), auch der neueste. Schon nachgeladene ältere Seiten bleiben. Kam während der
 * Abfrage auf diesem Handy etwas dazu, darf ihre Antwort nicht hier landen.
 */
export function mischeErsteSeite(alt: Scan[], seite: Scan[], hatMehr: boolean): Scan[] {
    const aelteste = Math.min(...seite.map(s => s.id))
    const bleibt = alt.filter(s => hatMehr && s.id < aelteste)
    return mischeScans(bleibt, seite)
}
