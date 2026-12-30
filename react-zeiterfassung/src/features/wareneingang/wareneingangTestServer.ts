import { vi } from 'vitest'
import { detail, kontrolle, lieferung } from './testdaten'
import type { KontrolleErgebnis, KontrollEingabe, Lieferung, LieferungDetail, WareneingangStand } from './wareneingang'

export const json = (daten: unknown, status = 200) => new Response(JSON.stringify(daten), { status })

const KONFLIKT = {
    SCHON_KONTROLLIERT: 'Diese Lieferung wurde schon kontrolliert.',
    NEU_GELESEN: 'Der Lieferschein wurde inzwischen neu gelesen. Bitte noch einmal prüfen.',
    AUSGESCHALTET: 'Die Wareneingangskontrolle ist ausgeschaltet.',
    ANDERE_LIEFERUNG: 'Diese Angaben gehören zu einer anderen Lieferung. Bitte öffne die Lieferung neu.',
    WIRD_GESPEICHERT: 'Diese Lieferung wird gerade gespeichert. Bitte versuch es gleich noch einmal.',
}
export const konflikt = (code: keyof typeof KONFLIKT) => json({ code, message: KONFLIKT[code] }, 409)

/** Nachgestellter Server für die Tests des Wareneingangs: merkt sich Kontrollen, Fotos und alle Aufrufe. */
export function testServer(anfang: { stand?: Partial<WareneingangStand>; details?: LieferungDetail[]; liste?: Lieferung[] } = {}) {
    const server = {
        netz: true,
        stand: { erweitert: true, darfKontrollieren: true, offen: 2, ...anfang.stand },
        details: anfang.details ?? [detail()],
        liste: anfang.liste,
        kontrollen: [] as KontrollEingabe[],
        fotos: [] as { kontrolleId: number; fotoId: string; positionId: string | null; datei: File }[],
        aufrufe: [] as string[],
        /** Antwort für genau einen Aufruf, z. B. `'POST /api/wareneingang/lieferungen/55/kontrolle'`. */
        sonder: new Map<string, () => Response | Promise<Response>>(),
        /** Der Server speichert, aber die Antwort kommt nicht mehr an. */
        antwortVerloren: false,
        /** Die Kontrolle ist noch unterwegs: Das Handy hat keine Antwort, gespeichert wird erst beim nächsten Speichern. */
        haengt: false,
    }
    const ergebnisse = new Map<string, KontrolleErgebnis>()
    const unterwegs: KontrollEingabe[] = []
    const speichere = (gemeint: LieferungDetail, eingabe: KontrollEingabe) => {
        server.kontrollen.push(eingabe)
        const mangel = eingabe.positionen.some(p => p.mangel)
        gemeint.kontrolle = kontrolle({ ergebnis: mangel ? 'MANGEL' : 'PASST', reklamationId: mangel ? 12 : null })
        const ergebnis = { kontrolle: gemeint.kontrolle, positionen: eingabe.positionen.map((_, i) => ({ eingabeIndex: i, id: 500 + i })) }
        ergebnisse.set(eingabe.vorgangId, ergebnis)
        return ergebnis
    }
    vi.stubGlobal('fetch', vi.fn(async (adresse: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(adresse), 'http://localhost')
        const art = init?.method ?? 'GET'
        server.aufrufe.push(`${art} ${url.pathname}${url.search}`)
        if (!server.netz) throw new TypeError('Failed to fetch')
        const sonder = server.sonder.get(`${art} ${url.pathname}`)
        if (sonder) return sonder()
        if (url.pathname === '/api/wareneingang/stand') return json(server.stand)
        if (url.pathname === '/api/wareneingang/lieferungen') {
            const suche = (url.searchParams.get('suche') ?? '').toLowerCase()
            const alle = (server.liste ?? server.details.filter(d => !d.kontrolle).map(d => d.lieferung))
                .filter(l => `${l.lieferantName} ${l.nummer}`.toLowerCase().includes(suche))
            const [seite, groesse] = [Number(url.searchParams.get('page')), Number(url.searchParams.get('size'))]
            return json({ eintraege: alle.slice(seite * groesse, (seite + 1) * groesse), gesamt: alle.length, seite, seitenGroesse: groesse })
        }
        const foto = /^\/api\/wareneingang\/kontrollen\/(\d+)\/fotos$/.exec(url.pathname)
        if (foto) {
            const daten = init!.body as FormData
            server.fotos.push({ kontrolleId: Number(foto[1]), fotoId: String(daten.get('fotoId')), positionId: daten.get('positionId') as string | null, datei: daten.get('datei') as File })
            return json({ id: server.fotos.length }, 201)
        }
        const vorgang = /^\/api\/wareneingang\/kontrollen\/vorgang\/(.+)$/.exec(url.pathname)
        if (vorgang) return ergebnisse.has(vorgang[1]) ? json(ergebnisse.get(vorgang[1])) : json({ message: 'Diese Kontrolle gibt es nicht.' }, 404)
        const [, id, was] = /^\/api\/wareneingang\/lieferungen\/(\d+)(\/kontrolle)?$/.exec(url.pathname) ?? []
        const gemeint = server.details.find(d => d.lieferung.id === Number(id))
        if (!gemeint) return json({ message: 'Diese Lieferung gibt es nicht.' }, 404)
        if (!server.stand.erweitert && !was) return konflikt('AUSGESCHALTET')
        if (!was) return json(gemeint)
        const eingabe = JSON.parse(String(init!.body)) as KontrollEingabe
        if (server.haengt) {
            unterwegs.push(eingabe)
            throw new TypeError('Failed to fetch')
        }
        const spaet = unterwegs.shift()
        if (spaet && !gemeint.kontrolle) speichere(gemeint, spaet)
        let ergebnis = ergebnisse.get(eingabe.vorgangId)
        if (!ergebnis) {
            if (gemeint.kontrolle) return konflikt('SCHON_KONTROLLIERT')
            if (eingabe.stand !== gemeint.stand) return konflikt('NEU_GELESEN')
            ergebnis = speichere(gemeint, eingabe)
        }
        if (server.antwortVerloren) {
            server.antwortVerloren = false
            throw new TypeError('Failed to fetch')
        }
        return json(ergebnis, 201)
    }))
    return server
}

export const vieleLieferungen = (anzahl: number) => Array.from({ length: anzahl }, (_, i) => lieferung({ id: 1000 - i, nummer: `LS-${1000 - i}` }))
