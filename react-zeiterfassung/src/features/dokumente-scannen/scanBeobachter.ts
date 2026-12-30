import { eigeneMitarbeiterId } from '../../services/meinCache'
import type { Scan } from './scan'
import { ApiFehler } from '../../lib/apiAnfrage'
import { ladeScan, ladeScans } from './scanApi'
import { beiHochgeladen } from './scanWarteschlange'

/**
 * Behält im Auge, was das Programm gerade liest, egal auf welcher Seite der Nutzer ist. Der eine
 * Weg, auf dem nachgefragt wird: Die Scan-Liste und die Hinweise auf anderen Seiten hängen beide hier.
 */

/** Abstände zwischen zwei Abfragen. Werden länger, damit nichts dauernd funkt. */
const ABSTAENDE_S = [2, 3, 5, 8, 15, 30, 60]
/** Ab hier ist eine Seite der Liste billiger als jeder Scan einzeln. */
const EINZELN_HOECHSTENS = 3

export interface ScanErgebnis {
    /** Fertig gelesen, jeder Scan genau einmal. */
    fertig: Scan[]
    /** Gibt es nicht mehr. */
    weg: number[]
}

const empfaenger = new Set<(ergebnis: ScanErgebnis) => void>()
let offeneSeiten = 0
let timer: ReturnType<typeof setTimeout> | undefined
let runde = 0
let fragt = false

/** Nur Nummern, je Mitarbeiter getrennt. So übersteht das Warten einen Neustart der App. */
const schluessel = (mitarbeiterId: number) => `scans_werden_gelesen@${mitarbeiterId}`

function lies(): Set<number> {
    const nutzer = eigeneMitarbeiterId()
    if (nutzer === null) return new Set()
    try {
        const ids: unknown = JSON.parse(localStorage.getItem(schluessel(nutzer)) ?? '[]')
        return new Set(Array.isArray(ids) ? ids.filter((id): id is number => typeof id === 'number') : [])
    } catch {
        return new Set()
    }
}

function schreibe(ids: Set<number>) {
    const nutzer = eigeneMitarbeiterId()
    if (nutzer === null) return
    try {
        if (ids.size > 0) localStorage.setItem(schluessel(nutzer), JSON.stringify([...ids]))
        else localStorage.removeItem(schluessel(nutzer))
    } catch (fehler) {
        console.warn('[Scan] Offene Scans nicht gemerkt:', fehler instanceof Error ? fehler.name : 'unbekannt')
    }
}

/** Meldet Ergebnisse von Scans, auf die gewartet wurde. */
export function beiErgebnis(empfange: (ergebnis: ScanErgebnis) => void): () => void {
    empfaenger.add(empfange)
    return () => { empfaenger.delete(empfange) }
}

/** Die Scan-Seite und die Auswahl der Positionen zeigen Ergebnisse selbst. Solange eine davon offen ist, braucht es keinen Hinweis. */
export function scanSeiteOffen(): () => void {
    offeneSeiten++
    return () => { offeneSeiten-- }
}
export const istScanSeiteOffen = (): boolean => offeneSeiten > 0

/** Neuer Stand vom Server, egal woher: merkt sich, was noch gelesen wird, und meldet, was fertig geworden ist. */
export function meldeStand(scans: Scan[]): void {
    verarbeite(scans, [], [])
}

function verarbeite(scans: Scan[], weg: number[], vergessen: number[]) {
    const wartend = lies()
    const vorher = wartend.size
    let neu = false
    const fertig: Scan[] = []
    for (const scan of scans) {
        if (scan.stand !== 'WIRD_GELESEN') {
            if (wartend.delete(scan.id)) fertig.push(scan)
        } else if (!wartend.has(scan.id)) {
            wartend.add(scan.id)
            neu = true
        }
    }
    for (const id of [...weg, ...vergessen]) wartend.delete(id)
    if (neu || wartend.size !== vorher) schreibe(wartend)
    if (neu) {
        halteAn()
        runde = 0
    }
    if (fertig.length + weg.length > 0) empfaenger.forEach(empfange => empfange({ fertig, weg }))
    plane()
}

function halteAn() {
    clearTimeout(timer)
    timer = undefined
}

function plane() {
    if (fragt || timer !== undefined) return
    if (lies().size === 0) return
    timer = setTimeout(() => {
        timer = undefined
        // Im Hintergrund ruht die Abfrage; beim Zurückkommen stößt `wiederDa` sie an.
        if (document.visibilityState === 'visible') void frage()
    }, ABSTAENDE_S[Math.min(runde++, ABSTAENDE_S.length - 1)] * 1000)
}

async function frage(): Promise<void> {
    const nutzer = eigeneMitarbeiterId()
    let ids = [...lies()]
    if (fragt || ids.length === 0) return
    fragt = true
    const gelesen: Scan[] = []
    const weg: number[] = []
    const vergessen: number[] = []
    try {
        if (ids.length > EINZELN_HOECHSTENS) {
            gelesen.push(...(await ladeScans(0)).eintraege)
            const da = new Set(gelesen.map(s => s.id))
            ids = ids.filter(id => !da.has(id))
        }
        await Promise.all(ids.map(id => ladeScan(id).then(scan => { gelesen.push(scan) }, (fehler: unknown) => {
            const status = fehler instanceof ApiFehler ? fehler.status : 0
            if (status === 404) weg.push(id)
            // Recht entzogen: Nachfragen hilft nicht mehr.
            else if (status === 403) vergessen.push(id)
        })))
    } catch (fehler) {
        // Recht entzogen: wie beim einzelnen Scan alle vergessen. Kein Netz oder gestört: Die nächste Runde fragt wieder.
        if (fehler instanceof ApiFehler && fehler.status === 403) vergessen.push(...ids)
    } finally {
        fragt = false
    }
    // Inzwischen kann sich jemand anders angemeldet haben. Dessen Hinweise sind das nicht.
    if (eigeneMitarbeiterId() === nutzer) verarbeite(gelesen, weg, vergessen)
    else plane()
}

function wiederDa() {
    if (document.visibilityState !== 'visible') return
    halteAn()
    runde = 0
    // Die Scan-Seite lädt beim Zurückkommen ihre Liste selbst und meldet den Stand hierher.
    if (istScanSeiteOffen()) plane()
    else void frage()
}

/** Angemeldet oder App geöffnet: da weitermachen, wo es aufgehört hat. */
export function starteBeobachter(): void {
    document.addEventListener('visibilitychange', wiederDa)
    window.addEventListener('online', wiederDa)
    wiederDa()
}

export function beendeBeobachter(): void {
    document.removeEventListener('visibilitychange', wiederDa)
    window.removeEventListener('online', wiederDa)
    halteAn()
    runde = 0
}

// Auf alles, was dieses Handy hochlädt, wartet jemand, auch wenn die Antwort schon das Ergebnis ist.
beiHochgeladen(scan => {
    schreibe(lies().add(scan.id))
    meldeStand([scan])
})
