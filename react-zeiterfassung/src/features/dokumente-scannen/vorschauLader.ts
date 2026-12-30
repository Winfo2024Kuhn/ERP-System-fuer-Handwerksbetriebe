import { kleinesBild } from './kleinesBild'
import { ApiFehler } from '../../lib/apiAnfrage'
import { ladeVorschau } from './scanApi'

/**
 * Kleine Vorschaubilder für die Liste. `<img src>` kann den Anmelde-Code nicht mitschicken, deshalb
 * wird geladen und als Blob gezeigt. Höchstens zwei Abfragen gleichzeitig: Von außen erlaubt der
 * Handy-Zugang nur zehn Anfragen je Sekunde.
 */
const GLEICHZEITIG = 2
const MERKEN = 60
const PAUSE_MS = 2_000

const gemerkt = new Map<number, Blob>()
const schlange: (() => void)[] = []
let laufend = 0

async function mitPlatz<T>(arbeit: () => Promise<T>): Promise<T> {
    if (laufend >= GLEICHZEITIG) await new Promise<void>(frei => schlange.push(frei))
    laufend++
    try {
        return await arbeit()
    } finally {
        laufend--
        schlange.shift()?.()
    }
}

/** Bei „zu viele Anfragen“ oder ausgelastetem Server einmal kurz warten und noch einmal fragen. */
async function mitNachfassen(id: number): Promise<Blob> {
    try {
        return await ladeVorschau(id)
    } catch (fehler) {
        if (!(fehler instanceof ApiFehler) || ![429, 503].includes(fehler.status)) throw fehler
        await new Promise(weiter => setTimeout(weiter, PAUSE_MS))
        return ladeVorschau(id)
    }
}

/** @param nochGebraucht wird vor dem Laden gefragt: weggescrollte Karten laden nicht mehr */
export async function kleineVorschau(id: number, nochGebraucht: () => boolean): Promise<Blob | null> {
    return mitPlatz(async () => {
        const da = gemerkt.get(id)
        if (da) return da
        if (!nochGebraucht()) return null
        const bild = await mitNachfassen(id)
        // Verkleinert merken: 25 ganze Seiten nebeneinander sind dem iPhone zu viel Speicher.
        const klein = await kleinesBild(bild) ?? bild
        gemerkt.set(id, klein)
        if (gemerkt.size > MERKEN) gemerkt.delete(gemerkt.keys().next().value!)
        return klein
    })
}

export function leereVorschauen(): void {
    gemerkt.clear()
}
