import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { scan } from './testdaten'
import type { Scan } from './scan'

type Modul = typeof import('./scanBeobachter')
let b: Modul
let ergebnis = vi.fn<(e: { fertig: Scan[]; weg: number[] }) => void>()
/** Was der Server gerade zu einer Nummer sagt. */
let stand: Map<number, Scan>
const abfragen = () => vi.mocked(fetch).mock.calls.map(([url]) => String(url))
const anmelden = (id: number) => localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id, name: 'Max Mustermann' }))
const liest = (id: number) => scan({ id, stand: 'WIRD_GELESEN' })
const sichtbar = (wert: 'visible' | 'hidden') => {
    vi.spyOn(document, 'visibilityState', 'get').mockReturnValue(wert)
    document.dispatchEvent(new Event('visibilitychange'))
}

/** Neues Modul = App neu geöffnet. */
async function appNeuStarten() {
    b?.beendeBeobachter()
    vi.resetModules()
    b = await import('./scanBeobachter')
    ergebnis = vi.fn()
    b.beiErgebnis(ergebnis)
}

beforeEach(async () => {
    vi.useFakeTimers()
    localStorage.clear()
    anmelden(7)
    stand = new Map()
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        const id = Number(url.split('/').pop())
        const s = stand.get(id)
        return s ? new Response(JSON.stringify(s)) : new Response('{}', { status: 404 })
    }))
    await appNeuStarten()
})
afterEach(() => {
    b.beendeBeobachter()
    vi.useRealTimers()
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
})

describe('Scans im Auge behalten', () => {
    it('fragt mit wachsendem Abstand nach und hört auf, wenn alles gelesen ist', async () => {
        stand.set(1, liest(1))
        b.meldeStand([liest(1)])
        await vi.advanceTimersByTimeAsync(2000)
        expect(abfragen()).toEqual(['/api/scans/1'])
        await vi.advanceTimersByTimeAsync(2000)
        expect(abfragen()).toHaveLength(1)
        await vi.advanceTimersByTimeAsync(1000)
        expect(abfragen()).toHaveLength(2)
        stand.set(1, scan({ id: 1 }))
        await vi.advanceTimersByTimeAsync(5000)
        expect(ergebnis).toHaveBeenCalledExactlyOnceWith({ fertig: [scan({ id: 1 })], weg: [] })
        await vi.advanceTimersByTimeAsync(300_000)
        expect(abfragen()).toHaveLength(3)
    })

    it('übersteht einen Neustart der App und meldet jedes Ergebnis nur einmal', async () => {
        b.meldeStand([liest(1)])
        await appNeuStarten()
        stand.set(1, scan({ id: 1 }))
        b.starteBeobachter()
        await vi.advanceTimersByTimeAsync(0)
        expect(ergebnis).toHaveBeenCalledTimes(1)
        await appNeuStarten()
        b.starteBeobachter()
        await vi.advanceTimersByTimeAsync(60_000)
        b.meldeStand([scan({ id: 1 })])
        expect(ergebnis).not.toHaveBeenCalled()
    })

    it('meldet mehrere, die zugleich fertig sind, in einem Zug', async () => {
        for (const id of [1, 2]) stand.set(id, scan({ id }))
        b.meldeStand([liest(1), liest(2), liest(3)])
        await vi.advanceTimersByTimeAsync(2000)
        expect(ergebnis).toHaveBeenCalledTimes(1)
        const { fertig, weg } = ergebnis.mock.calls[0][0]
        expect(fertig.map(s => s.id)).toEqual([1, 2])
        // Gibt es nicht mehr (404): vergessen statt ewig fragen.
        expect(weg).toEqual([3])
    })

    it('gibt Ergebnisse nie an den nächsten Mitarbeiter am selben Handy weiter', async () => {
        stand.set(1, liest(1))
        b.meldeStand([liest(1)])
        b.starteBeobachter()
        let antworte: (r: Response) => void = () => {}
        vi.mocked(fetch).mockReturnValueOnce(new Promise(r => { antworte = r }))
        await vi.advanceTimersByTimeAsync(2000)
        b.beendeBeobachter()
        anmelden(8)
        antworte(new Response(JSON.stringify(scan({ id: 1 }))))
        b.starteBeobachter()
        await vi.advanceTimersByTimeAsync(60_000)
        expect(ergebnis).not.toHaveBeenCalled()
        const vorher = abfragen().length
        // Meldet sich der Erste wieder an, geht es für ihn weiter.
        b.beendeBeobachter()
        anmelden(7)
        stand.set(1, scan({ id: 1 }))
        b.starteBeobachter()
        await vi.advanceTimersByTimeAsync(0)
        expect(abfragen().length).toBe(vorher + 1)
        expect(ergebnis).toHaveBeenCalledTimes(1)
    })

    it('ruht im Hintergrund und fragt beim Zurückkommen sofort', async () => {
        stand.set(1, liest(1))
        b.starteBeobachter()
        b.meldeStand([liest(1)])
        sichtbar('hidden')
        await vi.advanceTimersByTimeAsync(300_000)
        expect(abfragen()).toHaveLength(0)
        stand.set(1, scan({ id: 1 }))
        sichtbar('visible')
        await vi.advanceTimersByTimeAsync(0)
        expect(ergebnis).toHaveBeenCalledTimes(1)
    })

    it.each([3, 4])('hört bei %i Scans auf zu fragen, wenn das Recht entzogen ist', async anzahl => {
        vi.mocked(fetch).mockImplementation(async () => new Response('{}', { status: 403 }))
        b.meldeStand(Array.from({ length: anzahl }, (_, i) => liest(i + 1)))
        await vi.advanceTimersByTimeAsync(2000)
        const danach = abfragen().length
        expect(danach).toBeGreaterThan(0)
        await vi.advanceTimersByTimeAsync(300_000)
        expect(abfragen()).toHaveLength(danach)
        expect(ergebnis).not.toHaveBeenCalled()
    })

    it('bleibt ohne Netz dran', async () => {
        vi.mocked(fetch).mockRejectedValueOnce(new TypeError('offline'))
        stand.set(1, scan({ id: 1 }))
        b.meldeStand([liest(1)])
        await vi.advanceTimersByTimeAsync(2000)
        expect(ergebnis).not.toHaveBeenCalled()
        await vi.advanceTimersByTimeAsync(3000)
        expect(ergebnis).toHaveBeenCalledTimes(1)
    })
})
