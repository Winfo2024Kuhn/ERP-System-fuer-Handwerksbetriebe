import { vi } from 'vitest'
import type { Scan, ScanRechte } from './scan'
import { rechte } from './testdaten'

const json = (daten: unknown, status = 200) => new Response(JSON.stringify(daten), { status })

/** Nachgestellter Server für die Tests der Seite: merkt sich Scans, Rechte und alle Aufrufe. */
export function testServer(anfang: { scans?: Scan[]; rechte?: ScanRechte } = {}) {
    const server = {
        scans: anfang.scans ?? [],
        rechte: anfang.rechte ?? rechte(),
        aufrufe: [] as { art: string; pfad: string; body?: unknown }[],
        /** Antwort für genau einen Aufruf, z. B. `'PUT /api/scans/1'`. */
        sonder: new Map<string, () => Response | Promise<Response>>(),
        nachUpload: undefined as undefined | (() => Scan),
    }
    /** Nach „Verstanden“ nicht mehr in der Liste, einzeln aber wie beim echten Server weiter abrufbar. */
    const gesehen: Scan[] = []
    vi.stubGlobal('fetch', vi.fn(async (adresse: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(adresse), 'http://localhost')
        const art = init?.method ?? 'GET'
        const body = typeof init?.body === 'string' ? JSON.parse(init.body) as Partial<Scan> : init?.body
        server.aufrufe.push({ art, pfad: url.pathname + url.search, body })
        const sonder = server.sonder.get(`${art} ${url.pathname}`)
        if (sonder) return sonder()
        if (url.pathname === '/api/scans/rechte') return json(server.rechte)
        if (url.pathname === '/api/scans' && art === 'POST') {
            const neu = server.nachUpload!()
            server.scans = [neu, ...server.scans]
            return json(neu)
        }
        if (url.pathname === '/api/scans') {
            const seite = Number(url.searchParams.get('page'))
            return json({ eintraege: server.scans.slice(seite * 25, seite * 25 + 25), hatMehr: server.scans.length > seite * 25 + 25 })
        }
        const [, id, was] = /^\/api\/scans\/(\d+)(?:\/(\w+))?$/.exec(url.pathname) ?? []
        const scan = [...server.scans, ...gesehen].find(s => s.id === Number(id))
        if (!scan) return json({ message: 'Nicht gefunden.' }, 404)
        if (was === 'vorschau') return new Response(new Blob(['bild'], { type: 'image/jpeg' }))
        if (was === 'gesehen') {
            server.scans = server.scans.filter(s => s !== scan)
            gesehen.push(scan)
            return new Response(null, { status: 204 })
        }
        if (art === 'PUT') {
            if ((body as Partial<Scan>).version !== scan.version) return json({ message: 'Der Eintrag wurde inzwischen geändert. Bitte sieh ihn dir noch einmal an.' }, 409)
            Object.assign(scan, body, { stand: 'FERTIG', meldung: null, version: scan.version + 1 })
        }
        return json(scan)
    }))
    return server
}
