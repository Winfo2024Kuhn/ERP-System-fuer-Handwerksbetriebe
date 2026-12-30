import { neueKennung } from '../../services/dateiSpeicher'
import { eigeneDB } from '../../services/eigeneDB'
import { eigeneMitarbeiterId } from '../../services/meinCache'
import type { PositionsEingabe } from './kontrolle'
import type { KontrollEingabe } from './wareneingang'

/** Eine abgeschickte Eingabe. `ids` nennt je Eintrag die Position auf dem Handy. */
export interface Sendung {
    eingabe: KontrollEingabe
    ids: string[]
}

/**
 * Angefangene Kontrolle auf dem Handy. Sie übersteht das Schließen der App (iPhones werfen die App
 * gern hinaus, während die Kamera offen ist) und ein Speichern, dessen Antwort nie ankam.
 */
export interface Entwurf {
    lieferungId: number
    /** Für den nächsten neuen Versuch. Daran erkennt der Server eine Wiederholung. */
    vorgangId: string
    eingaben: PositionsEingabe[]
    /** Abgeschickt, aber ohne Antwort, ältester zuerst. Jede Fassung hat ihre eigene `vorgangId`. */
    gesendet: Sendung[]
    /** Wann zuletzt etwas eingetragen wurde. Setzt der Speicher selbst. */
    geaendertAm?: number
}

const oeffne = eigeneDB('wareneingang-entwuerfe', db => { db.createObjectStore('entwuerfe') })
/** Je Mitarbeiter getrennt, damit am gemeinsam genutzten Handy niemand fremde Eingaben sieht. */
const praefix = () => `${eigeneMitarbeiterId()}@`
const schluessel = (lieferungId: number) => `${praefix()}${lieferungId}`

/**
 * Nimmt das Handy nichts mehr an (Speicher voll), geht die Kontrolle trotzdem weiter: Die Eingaben
 * stehen dann nur auf der offenen Seite.
 */
function ohneSpeicher(fehler: unknown): undefined {
    console.warn('[Wareneingang] Entwurf nicht gesichert:', fehler instanceof Error ? fehler.name : 'unbekannt')
    return undefined
}

/** Angefangene Kontrolle oder eine neue mit frischer `vorgangId`. */
export async function ladeEntwurf(lieferungId: number): Promise<Entwurf> {
    const da = await oeffne().then(db => db.get('entwuerfe', schluessel(lieferungId))).catch(ohneSpeicher) as Entwurf | undefined
    return da ?? { lieferungId, vorgangId: neueKennung(), eingaben: [], gesendet: [] }
}

export async function speichereEntwurf(entwurf: Entwurf): Promise<void> {
    await oeffne().then(db => db.put('entwuerfe', { ...entwurf, geaendertAm: Date.now() }, schluessel(entwurf.lieferungId))).catch(ohneSpeicher)
}

export async function loescheEntwurf(lieferungId: number): Promise<void> {
    await oeffne().then(db => db.delete('entwuerfe', schluessel(lieferungId))).catch(ohneSpeicher)
}

/** Alle angefangenen Kontrollen des angemeldeten Mitarbeiters. */
export async function eigeneEntwuerfe(): Promise<Entwurf[]> {
    const start = praefix()
    return (await oeffne()).getAll('entwuerfe', IDBKeyRange.bound(start, `${start}\uffff`)) as Promise<Entwurf[]>
}
