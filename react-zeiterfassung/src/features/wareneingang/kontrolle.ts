import { formatDecimalInput, validateDecimalInput } from '../../lib/numberInput'
import type { KontrollPosition, Mangel, Position, PositionsHinweis } from './wareneingang'

/** Regeln der Kontrolle, ohne Oberfläche: was vorbelegt ist, was ein Mangel ist und was zum Server geht. */

/** Grenzen des Servers (docs/WARENEINGANG.md). */
export const MAX_BEMERKUNG = 500
export const MAX_POSITIONEN = 300
export const MAX_FOTOS = 20
const MAX_MENGE = 999_999

/** Was der Mitarbeiter zu einer Position eingetragen hat. Mengen stehen als Text da, wie getippt. */
export interface PositionsEingabe {
    /** Schlüssel der Position oder eine eigene Kennung bei ergänzten. */
    id: string
    ergaenzt: boolean
    /** Bezeichnung vom Server, um die Position nach erneutem Lesen wiederzufinden. */
    gelesen: string
    bezeichnung: string
    einheit: string
    lautLieferschein: string
    angekommen: string
    mangel: Mangel | null
    /** „Menge falsch“ kommt aus dem Vergleich der Mengen, nicht vom Mitarbeiter. */
    mangelVonSelbst?: boolean
    /** „Angekommen“ ist von Hand eingetragen, nicht vorbelegt. */
    gezaehlt?: boolean
    bemerkung: string
}

export type Eingabefehler = Partial<Record<'bezeichnung' | 'lautLieferschein' | 'angekommen' | 'bemerkung', string>>

export const MANGEL_TEXT: Record<Mangel, string> = {
    MENGE_FALSCH: 'Menge falsch',
    FALSCHE_WARE: 'Falsche Ware',
    BESCHAEDIGT: 'Beschädigt',
}

export interface HinweisAnzeige {
    text: string
    /** `ruhig` ist keine Abweichung und steht nicht oben. */
    ton: 'ruhig' | 'gelb'
}

const HINWEIS: Record<PositionsHinweis, HinweisAnzeige> = {
    FEHLT_AUF_LIEFERSCHEIN: { text: 'Steht nicht auf dem Lieferschein', ton: 'gelb' },
    MEHR_ALS_BESTELLT: { text: 'Mehr als bestellt', ton: 'gelb' },
    NICHT_BESTELLT: { text: 'Nicht bestellt', ton: 'gelb' },
    EINHEIT_PRUEFEN: { text: 'Bitte prüfen: andere Einheit als bestellt', ton: 'gelb' },
    UNSICHER: { text: 'Bitte prüfen: Ist das die bestellte Ware?', ton: 'gelb' },
    NOCH_OFFEN: { text: 'Rest kommt noch', ton: 'ruhig' },
}

/** Einen unbekannten Hinweis vom Server zeigt eine ältere App als „bitte prüfen“, statt ihn zu verschweigen. */
export const hinweisAnzeige = (hinweis: PositionsHinweis | null): HinweisAnzeige | null =>
    hinweis === null ? null : HINWEIS[hinweis] ?? { text: 'Bitte prüfen', ton: 'gelb' }

export function teileAuf(positionen: Position[]): { abweichend: Position[]; uebrige: Position[] } {
    const weichtAb = (p: Position) => hinweisAnzeige(p.hinweis)?.ton === 'gelb'
    return { abweichend: positionen.filter(weichtAb), uebrige: positionen.filter(p => !weichtAb(p)) }
}

export function hauptknopfText(maengel: number, mitBestellung: boolean): string {
    if (maengel > 0) return `Ware annehmen (${maengel === 1 ? '1 Mangel' : `${maengel} Mängel`})`
    return `Alles passt laut ${mitBestellung ? 'Bestellung' : 'Lieferschein'}`
}

const ZAHL = new Intl.NumberFormat('de-DE', { maximumFractionDigits: 3 })

export function mengeText(menge: number | null, einheit: string | null): string {
    if (menge === null) return '–'
    return einheit ? `${ZAHL.format(menge)}\u00a0${einheit}` : ZAHL.format(menge)
}

const alsText = (menge: number | null) => menge === null ? '' : formatDecimalInput(menge)

/** Fertig getippte Menge, sonst `null`. */
export function alsMenge(text: string): number | null {
    const ergebnis = validateDecimalInput(text, { label: 'Menge', min: 0, max: MAX_MENGE })
    return ergebnis.valid ? ergebnis.value : null
}

/** Ist die Menge auf dem Lieferschein unlesbar, bleibt „Angekommen“ leer: Eine 0 hieße, es ist nichts da. */
export function vorbelegung(p: Position): PositionsEingabe {
    const angekommen = p.hinweis === 'FEHLT_AUF_LIEFERSCHEIN' ? 0 : p.lautLieferschein
    return {
        id: p.schluessel, ergaenzt: false, gelesen: p.bezeichnung, bezeichnung: p.bezeichnung, einheit: p.einheit ?? p.bestelltEinheit ?? '',
        lautLieferschein: alsText(p.lautLieferschein), angekommen: alsText(angekommen), mangel: null, bemerkung: '',
    }
}

export function neueEingabe(id: string): PositionsEingabe {
    return { id, ergaenzt: true, gelesen: '', bezeichnung: '', einheit: 'Stk', lautLieferschein: '', angekommen: '', mangel: null, bemerkung: '' }
}

/** Weicht die Menge vom Lieferschein ab, ist das von selbst „Menge falsch“. Ein anderer Mangel bleibt stehen. */
export function mitAngekommen(eingabe: PositionsEingabe, position: Position | null, text: string): PositionsEingabe {
    const neu = { ...eingabe, angekommen: text, gezaehlt: true }
    if (eingabe.mangel !== null && eingabe.mangel !== 'MENGE_FALSCH') return neu
    // Steht die Ware nicht auf dem Lieferschein, gibt es nichts, wovon die Menge abweicht.
    if (position === null && eingabe.lautLieferschein === '') return neu
    return vergleiche(neu)
}

/** Setzt „Menge falsch“ nach den beiden Mengen. Eine unfertige Zahl ändert nichts. */
function vergleiche(eingabe: PositionsEingabe): PositionsEingabe {
    const [soll, ist] = [alsMenge(eingabe.lautLieferschein), alsMenge(eingabe.angekommen)]
    if (soll === null || ist === null) return eingabe
    if (soll === ist) return { ...eingabe, mangel: null, mangelVonSelbst: false }
    return eingabe.mangel === null ? { ...eingabe, mangel: 'MENGE_FALSCH', mangelVonSelbst: true } : eingabe
}

/** Selbst gewählt. Das nimmt kein Vergleich der Mengen still zurück, nur eine neue Zählung. */
export const mitMangel = (eingabe: PositionsEingabe, mangel: Mangel | null): PositionsEingabe => ({ ...eingabe, mangel, mangelVonSelbst: false })

/** Falsch gelesene Menge berichtigen. „Angekommen“ zieht mit, solange niemand gezählt hat. Sonst wird neu verglichen. */
export function mitLautLieferschein(eingabe: PositionsEingabe, text: string): PositionsEingabe {
    const neu = { ...eingabe, lautLieferschein: text }
    if (!eingabe.gezaehlt && eingabe.angekommen === eingabe.lautLieferschein) return { ...neu, angekommen: text }
    return eingabe.gezaehlt && (eingabe.mangel === null || eingabe.mangelVonSelbst) ? vergleiche(neu) : neu
}

export function pruefe(eingabe: PositionsEingabe, position: Position | null): Eingabefehler {
    const fehler: Eingabefehler = {}
    if (!eingabe.bezeichnung.trim()) fehler.bezeichnung = 'Trag ein, was angekommen ist.'
    const laut = validateDecimalInput(eingabe.lautLieferschein, { label: 'Menge', min: 0, max: MAX_MENGE })
    if (!laut.valid) fehler.lautLieferschein = laut.message
    const angekommen = validateDecimalInput(eingabe.angekommen, { label: 'Menge', required: true, min: 0, max: MAX_MENGE })
    if (!angekommen.valid) {
        fehler.angekommen = angekommen.message
    } else if (eingabe.mangel === 'MENGE_FALSCH' && laut.valid) {
        // Falsch ist die Menge gegenüber dem Lieferschein oder gegenüber der Bestellung.
        const passtZumLieferschein = laut.value === null || laut.value === angekommen.value
        const passtZurBestellung = position?.bestellt == null || position.bestellt === angekommen.value
        const nichtsZuVergleichen = laut.value === null && position?.bestellt == null
        if (passtZumLieferschein && passtZurBestellung && !nichtsZuVergleichen) fehler.angekommen = 'Trag ein, wie viel wirklich angekommen ist.'
    }
    if (eingabe.bemerkung.trim().length > MAX_BEMERKUNG) fehler.bemerkung = `Höchstens ${MAX_BEMERKUNG} Zeichen.`
    return fehler
}

export function istAbweichung(eingabe: PositionsEingabe, position: Position | null): boolean {
    if (position === null || eingabe.mangel !== null || eingabe.bemerkung.trim()) return true
    const vorher = vorbelegung(position)
    return eingabe.bezeichnung.trim() !== vorher.bezeichnung
        || alsMenge(eingabe.lautLieferschein) !== alsMenge(vorher.lautLieferschein)
        || alsMenge(eingabe.angekommen) !== alsMenge(vorher.angekommen)
}

/**
 * Nur Abweichendes, Berichtigtes und Ergänztes geht zum Server. `ids` nennt zu jedem Eintrag die
 * Position auf dem Handy, damit die Fotos nach dem Speichern an die richtige kommen.
 */
export function alsKontrollPositionen(eingaben: PositionsEingabe[], positionen: Position[], mitFoto: ReadonlySet<string>): { positionen: KontrollPosition[]; ids: string[] } {
    const nachId = new Map(positionen.map(p => [p.schluessel, p]))
    const nurFoto = positionen.filter(p => mitFoto.has(p.schluessel) && !eingaben.some(e => e.id === p.schluessel)).map(vorbelegung)
    const gemeint = [...eingaben, ...nurFoto].filter(e => mitFoto.has(e.id) || istAbweichung(e, nachId.get(e.id) ?? null))
    return {
        ids: gemeint.map(e => e.id),
        positionen: gemeint.map(e => {
            const position = nachId.get(e.id)
            const [bezeichnung, laut] = [e.bezeichnung.trim(), alsMenge(e.lautLieferschein)]
            return {
                schluessel: position ? e.id : null,
                bezeichnung: position && bezeichnung === position.bezeichnung ? null : bezeichnung,
                einheit: position ? null : e.einheit.trim() || null,
                lautLieferschein: position && laut === position.lautLieferschein ? null : laut,
                angekommen: alsMenge(e.angekommen),
                mangel: e.mangel,
                bemerkung: e.bemerkung.trim() || null,
            }
        }),
    }
}

/**
 * Der Lieferschein wurde neu gelesen, die Schlüssel sind neu: Eingaben über die Bezeichnung wieder
 * zuordnen. Kommt sie nicht genau einmal vor, wird nicht geraten.
 */
export function passeAn(eingaben: PositionsEingabe[], positionen: Position[]): { eingaben: PositionsEingabe[]; umbenannt: Map<string, string>; verloren: string[] } {
    const umbenannt = new Map<string, string>()
    const verloren: string[] = []
    const neu = eingaben.flatMap(e => {
        if (e.ergaenzt || positionen.some(p => p.schluessel === e.id && p.bezeichnung === e.gelesen)) return [e]
        const gleiche = positionen.filter(p => p.bezeichnung === e.gelesen)
        const einmalig = gleiche.length === 1 && eingaben.filter(a => a.gelesen === e.gelesen).length === 1
        if (!einmalig) {
            verloren.push(e.id)
            return []
        }
        umbenannt.set(e.id, gleiche[0].schluessel)
        return [{ ...e, id: gleiche[0].schluessel }]
    })
    return { eingaben: neu, umbenannt, verloren }
}
