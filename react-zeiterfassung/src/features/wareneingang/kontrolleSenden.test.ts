import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { vorbelegung } from './kontrolle'
import { detail, kontrolle, lieferung } from './testdaten'
import { json, konflikt, testServer } from './wareneingangTestServer'

type Senden = typeof import('./kontrolleSenden')
type Fotos = typeof import('./fotoWarteschlange')
type Entwurf = import('./entwurfSpeicher').Entwurf
type Entwuerfe = typeof import('./entwurfSpeicher')
let s: Senden
let f: Fotos
let e: Entwuerfe
let mitarbeiter = 100

const foto = (name = 'IMG_1.jpg') => new File(['bild'], name, { type: 'image/jpeg' })
const STAND = detail()
const [p1, p2] = STAND.positionen
const beschaedigt = { ...vorbelegung(p1), mangel: 'BESCHAEDIGT' as const, bemerkung: '1 Rohr verbogen' }

async function appNeuStarten() {
    f?.beendeFotoUebertragung()
    vi.resetModules()
    s = await import('./kontrolleSenden')
    f = await import('./fotoWarteschlange')
    e = await import('./entwurfSpeicher')
}

beforeEach(async () => {
    localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++mitarbeiter, name: 'Max Mustermann' }))
    await appNeuStarten()
})
afterEach(() => { f.beendeFotoUebertragung(); vi.unstubAllGlobals(); localStorage.clear() })

const hochgeladen = (server: ReturnType<typeof testServer>, anzahl: number) => vi.waitFor(() => expect(server.fotos).toHaveLength(anzahl))

describe('Kontrolle senden', () => {
    it('speichert erst und lädt dann die Fotos an die richtige Position', async () => {
        const server = testServer()
        await f.legeFotoAb(foto('mangel.jpg'), 55, 'L1')
        await f.legeFotoAb(foto('lkw.jpg'), 55, null)
        expect(server.aufrufe).toEqual([])
        expect(f.wartendeFotos()).toEqual([])

        const entwurf = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }
        const ergebnis = await s.sendeKontrolle(entwurf, STAND)
        expect(ergebnis).toMatchObject({ kontrolle: { ergebnis: 'MANGEL', reklamationId: 12 }, aeltereFassung: false })
        await hochgeladen(server, 2)
        expect(server.fotos.map(x => [x.datei.name, x.kontrolleId, x.positionId])).toEqual([['mangel.jpg', 9, '500'], ['lkw.jpg', 9, null]])
        expect(await e.ladeEntwurf(55)).toMatchObject({ eingaben: [], gesendet: [] })
        expect((await e.ladeEntwurf(55)).vorgangId).not.toBe(entwurf.vorgangId)
    })

    it('ohne Netz: Eingaben und Fotos bleiben, der zweite Versuch nimmt dieselbe vorgangId', async () => {
        const server = testServer()
        server.netz = false
        await f.legeFotoAb(foto(), 55, 'L1')
        const entwurf = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toMatchObject({ status: 0 })

        await appNeuStarten()
        const danach = await e.ladeEntwurf(55)
        expect(danach).toMatchObject({ vorgangId: entwurf.vorgangId, eingaben: [beschaedigt] })
        expect(await f.entwurfsFotos(55)).toHaveLength(1)

        server.netz = true
        await s.sendeKontrolle(danach, STAND)
        expect(server.kontrollen.map(k => k.vorgangId)).toEqual([entwurf.vorgangId])
        await hochgeladen(server, 1)
    })

    it('Antwort verloren und App zu: holt das Ergebnis beim nächsten Start nach und lädt die Fotos hoch', async () => {
        const server = testServer()
        server.antwortVerloren = true
        await f.legeFotoAb(foto(), 55, 'L1')
        const entwurf = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toMatchObject({ status: 0 })
        expect(server.kontrollen).toHaveLength(1)

        await appNeuStarten()
        await s.starteWareneingang()
        await hochgeladen(server, 1)
        expect(server.kontrollen).toHaveLength(1)
        expect(server.fotos[0].positionId).toBe('500')
    })

    it('schickt von selbst nichts, was der Server noch nicht hat', async () => {
        const server = testServer()
        server.netz = false
        await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }, STAND)).rejects.toThrow()
        server.netz = true
        await s.starteWareneingang()
        expect(server.kontrollen).toEqual([])
        expect((await e.ladeEntwurf(55)).eingaben).toHaveLength(1)
    })

    it('sagt es, wenn schon die erste Fassung gespeichert war und danach noch geändert wurde', async () => {
        const server = testServer()
        server.antwortVerloren = true
        await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }, STAND)).rejects.toThrow()
        const geaendert = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt, { ...vorbelegung(p2), mangel: 'FALSCHE_WARE' as const }] }
        await expect(s.sendeKontrolle(geaendert, STAND)).resolves.toMatchObject({ aeltereFassung: true })
        expect(server.kontrollen).toHaveLength(1)
    })

    it('räumt Eingaben und Fotos weg, wenn inzwischen jemand anders kontrolliert hat', async () => {
        const server = testServer({ details: [detail({ kontrolle: kontrolle({ von: 'Erika Mustermann' }) })] })
        await f.legeFotoAb(foto(), 55, null)
        await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }, STAND)).rejects.toMatchObject({ status: 409 })
        await s.verwerfeEntwurf(55)
        expect(await f.entwurfsFotos(55)).toEqual([])
        expect(server.fotos).toEqual([])
    })
})

const KONTROLLE = 'POST /api/wareneingang/lieferungen/55/kontrolle'
const VORGANG = 'GET /api/wareneingang/kontrollen/vorgang/'

/** Ein Versuch mit Foto: Der Server hat die Kontrolle, die Antwort kam nie an. */
async function verloreneAntwort(server: ReturnType<typeof testServer>, id = 55) {
    await f.legeFotoAb(foto(), id, 'L1')
    const entwurf = { ...await e.ladeEntwurf(id), eingaben: [beschaedigt] }
    server.antwortVerloren = true
    await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toMatchObject({ status: 0 })
    return e.ladeEntwurf(id)
}

describe('Verlorene Antwort klären', () => {
    it.each([
        ['die Lieferung inzwischen zusammengeführt ist', (server: ReturnType<typeof testServer>) => { server.details = [] }],
        ['die Kontrolle inzwischen ausgeschaltet ist', (server: ReturnType<typeof testServer>) => { server.stand.erweitert = false }],
    ])('geht über die vorgangId, auch wenn %s', async (_name, danach) => {
        const server = testServer()
        const { vorgangId } = await verloreneAntwort(server)
        danach(server)
        server.aufrufe.length = 0
        await s.starteWareneingang()
        await hochgeladen(server, 1)
        expect(server.fotos[0].positionId).toBe('500')
        expect(server.aufrufe[0]).toBe(VORGANG + vorgangId)
        expect(server.aufrufe.filter(a => a.endsWith('/kontrolle') || a.includes('/lieferungen'))).toEqual([])
        expect((await e.ladeEntwurf(55)).vorgangId).not.toBe(vorgangId)
    })
    it('nicht gespeichert (404): der Entwurf bleibt mit derselben vorgangId', async () => {
        const server = testServer()
        server.netz = false
        const entwurf = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toThrow()
        server.netz = true
        await s.starteWareneingang()
        expect(await e.ladeEntwurf(55)).toMatchObject({ vorgangId: entwurf.vorgangId, eingaben: [beschaedigt] })
    })
    it('ein Entwurf, der sich nicht klären lässt, hält die anderen nicht auf', async () => {
        const server = testServer({ details: [detail(), detail({ lieferung: lieferung({ id: 56 }) })] })
        const erster = await verloreneAntwort(server, 55)
        await verloreneAntwort(server, 56)
        server.sonder.set(VORGANG + erster.vorgangId, () => json({ message: 'Fehler' }, 500))
        await s.starteWareneingang()
        await hochgeladen(server, 1)
        expect(await e.ladeEntwurf(55)).toMatchObject({ vorgangId: erster.vorgangId, gesendet: [expect.anything()] })
        expect(await f.entwurfsFotos(55)).toHaveLength(1)
        expect(await f.entwurfsFotos(56)).toEqual([])
    })
})

describe('Abgelehnt oder nur aufgehalten', () => {
    it.each([
        ['401', () => json({}, 401)], ['403', () => json({}, 403)], ['429', () => json({}, 429)], ['500', () => json({}, 500)],
        ['AUSGESCHALTET', () => konflikt('AUSGESCHALTET')], ['WIRD_GESPEICHERT', () => konflikt('WIRD_GESPEICHERT')],
    ])('%s ist keine Absage: der unbeantwortete Versuch bleibt vermerkt', async (_name, antwort) => {
        const server = testServer()
        const entwurf = await verloreneAntwort(server)
        server.sonder.set(KONTROLLE, antwort)
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toThrow()
        expect((await e.ladeEntwurf(55)).gesendet).toEqual(entwurf.gesendet)
    })
    it.each([
        ['400', () => json({ message: 'Menge zu groß.' }, 400)], ['404', () => json({}, 404)],
        ['NEU_GELESEN', () => konflikt('NEU_GELESEN')], ['SCHON_KONTROLLIERT', () => konflikt('SCHON_KONTROLLIERT')],
    ])('%s ist eine Absage', async (_name, antwort) => {
        const server = testServer()
        server.sonder.set(KONTROLLE, antwort)
        const entwurf = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toThrow()
        expect(await e.ladeEntwurf(55)).toMatchObject({ vorgangId: entwurf.vorgangId, gesendet: [], eingaben: [beschaedigt] })
    })
    it('ANDERE_LIEFERUNG: die vorgangId ist verbraucht, der nächste Versuch bekommt eine neue', async () => {
        const server = testServer()
        server.sonder.set(KONTROLLE, () => konflikt('ANDERE_LIEFERUNG'))
        const entwurf = { ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toThrow()
        const danach = await e.ladeEntwurf(55)
        expect(danach).toMatchObject({ gesendet: [], eingaben: [beschaedigt] })
        expect(danach.vorgangId).not.toBe(entwurf.vorgangId)
    })
    it.each(['SCHON_KONTROLLIERT', 'ANDERE_LIEFERUNG'] as const)('%s nach einem unbeantworteten Versuch: es war die eigene Kontrolle', async code => {
        const server = testServer()
        const entwurf = await verloreneAntwort(server)
        server.sonder.set(KONTROLLE, () => konflikt(code))
        await expect(s.sendeKontrolle(entwurf, STAND)).resolves.toMatchObject({ kontrolle: { id: 9 }, aeltereFassung: false })
        await hochgeladen(server, 1)
    })
    it('SCHON_KONTROLLIERT, und nachsehen geht gerade nicht: nichts wird verworfen', async () => {
        const server = testServer()
        const entwurf = await verloreneAntwort(server)
        server.sonder.set(KONTROLLE, () => konflikt('SCHON_KONTROLLIERT'))
        server.sonder.set(VORGANG + entwurf.vorgangId, () => json({}, 503))
        await expect(s.sendeKontrolle(entwurf, STAND)).rejects.toMatchObject({ code: 'SCHON_KONTROLLIERT' })
        expect((await e.ladeEntwurf(55)).gesendet).toEqual(entwurf.gesendet)
        expect(await f.entwurfsFotos(55)).toHaveLength(1)
    })
})

describe('Geändert, solange ein früherer Versuch ungeklärt ist', () => {
    const falscheWare = { ...vorbelegung(p2), mangel: 'FALSCHE_WARE' as const }

    /** Abgeschickt, aber noch unterwegs: Weder das Handy noch die Nachfrage weiß, was daraus wird. */
    async function haengenderVersuch(server: ReturnType<typeof testServer>, eingaben: Entwurf['eingaben']) {
        server.haengt = true
        await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben }, STAND)).rejects.toMatchObject({ status: 0 })
        server.haengt = false
        return e.ladeEntwurf(55)
    }
    const gesendeteIds = (entwurf: Entwurf) => entwurf.gesendet.map(v => v.eingabe.vorgangId)

    it('Nachfrage 404, dann speichert der Server doch die erste Fassung: sie gilt, ihre Fotos sitzen richtig, die übrigen gehören zur ganzen Lieferung', async () => {
        const server = testServer()
        await f.legeFotoAb(foto('erste.jpg'), 55, 'L2')
        const erste = await haengenderVersuch(server, [falscheWare])
        await f.legeFotoAb(foto('zweite.jpg'), 55, 'L1')
        await expect(s.sendeKontrolle({ ...erste, eingaben: [beschaedigt, falscheWare] }, STAND)).resolves.toMatchObject({ kontrolle: { id: 9 }, aeltereFassung: true })

        expect(server.kontrollen.map(k => k.vorgangId)).toEqual([erste.vorgangId])
        await hochgeladen(server, 2)
        // In der zweiten Fassung stünde L2 an anderer Stelle.
        expect(server.fotos.map(x => [x.datei.name, x.positionId])).toEqual([['erste.jpg', '500'], ['zweite.jpg', null]])
        expect(await e.ladeEntwurf(55)).toMatchObject({ eingaben: [], gesendet: [] })
    })
    it('kommt die erste nie an, gilt die zweite unter eigener vorgangId', async () => {
        const server = testServer()
        server.netz = false
        await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }, STAND)).rejects.toThrow()
        server.netz = true
        const erste = await e.ladeEntwurf(55)
        await expect(s.sendeKontrolle({ ...erste, eingaben: [falscheWare] }, STAND)).resolves.toMatchObject({ aeltereFassung: false })
        expect(server.kontrollen).toEqual([expect.objectContaining({ positionen: [expect.objectContaining({ schluessel: 'L2' })] })])
        expect(server.kontrollen[0].vorgangId).not.toBe(erste.gesendet[0].eingabe.vorgangId)
    })
    it('merkt sich alle ungeklärten Versuche, auch über einen Neustart, und findet den gespeicherten', async () => {
        const server = testServer()
        await f.legeFotoAb(foto(), 55, 'L1')
        await haengenderVersuch(server, [beschaedigt])
        await haengenderVersuch(server, [beschaedigt, falscheWare])
        await appNeuStarten()
        const zwei = await e.ladeEntwurf(55)
        expect(new Set(gesendeteIds(zwei)).size).toBe(2)
        await expect(s.sendeKontrolle({ ...zwei, eingaben: [falscheWare] }, STAND)).resolves.toMatchObject({ aeltereFassung: true })
        expect(server.kontrollen.map(k => k.vorgangId)).toEqual([gesendeteIds(zwei)[0]])
        await hochgeladen(server, 1)
        expect(server.fotos[0].positionId).toBe('500')
    })
    it('zurück zur ersten Fassung ist eine Wiederholung der ersten', async () => {
        const server = testServer()
        const erste = await haengenderVersuch(server, [beschaedigt])
        const zwei = await haengenderVersuch(server, [falscheWare])
        await expect(s.sendeKontrolle({ ...zwei, eingaben: [beschaedigt] }, { ...STAND, stand: 'S2' })).resolves.toMatchObject({ aeltereFassung: false })
        expect(server.kontrollen).toEqual([erste.gesendet[0].eingabe])
    })
    it('bleibt beim Nachsehen nur einer offen, wird keiner vergessen und kein Foto gelöscht', async () => {
        const server = testServer()
        await f.legeFotoAb(foto(), 55, 'L1')
        const erste = await haengenderVersuch(server, [beschaedigt])
        server.sonder.set(KONTROLLE, () => {
            server.sonder.set(VORGANG + erste.vorgangId, () => json({}, 503))
            return konflikt('SCHON_KONTROLLIERT')
        })
        await expect(s.sendeKontrolle({ ...erste, eingaben: [falscheWare] }, STAND)).rejects.toMatchObject({ code: 'SCHON_KONTROLLIERT' })
        expect(gesendeteIds(await e.ladeEntwurf(55))).toContain(erste.vorgangId)
        expect(await f.entwurfsFotos(55)).toHaveLength(1)
    })
    it('NEU_GELESEN für die zweite Fassung vergisst die erste nicht', async () => {
        const server = testServer()
        const erste = await haengenderVersuch(server, [beschaedigt])
        server.sonder.set(KONTROLLE, () => konflikt('NEU_GELESEN'))
        await expect(s.sendeKontrolle({ ...erste, eingaben: [falscheWare] }, STAND)).rejects.toThrow()
        expect(gesendeteIds(await e.ladeEntwurf(55))).toEqual([erste.vorgangId])
    })
})

describe('Prüfwert der Positionen', () => {
    it('geht mit und bleibt bei der Wiederholung der ursprüngliche', async () => {
        const server = testServer()
        const entwurf = await verloreneAntwort(server)
        expect(server.kontrollen[0].stand).toBe('S1')
        let stand = ''
        server.sonder.set(KONTROLLE, () => { stand = JSON.parse(String(vi.mocked(fetch).mock.lastCall![1]!.body)).stand; return json({}, 503) })
        await expect(s.sendeKontrolle(entwurf, { ...STAND, stand: 'S2' })).rejects.toThrow()
        expect(stand).toBe('S1')
    })
})

describe('Handy-Speicher', () => {
    it('Fotos lassen sich nicht freigeben: der Entwurf bleibt und der nächste Start holt es nach', async () => {
        const server = testServer()
        await f.legeFotoAb(foto(), 55, 'L1')
        const put = IDBObjectStore.prototype.put
        IDBObjectStore.prototype.put = function (this: IDBObjectStore, wert: unknown, key?: IDBValidKey) {
            if (this.name === 'fotos') throw new DOMException('voll', 'QuotaExceededError')
            return key === undefined ? put.call(this, wert) : put.call(this, wert, key)
        }
        try {
            await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }, STAND)).resolves.toMatchObject({ kontrolle: { id: 9 } })
        } finally {
            IDBObjectStore.prototype.put = put
        }
        expect((await e.ladeEntwurf(55)).gesendet).toHaveLength(1)
        expect(server.fotos).toEqual([])
        await s.starteWareneingang()
        await hochgeladen(server, 1)
        expect((await e.ladeEntwurf(55)).gesendet).toEqual([])
    })
    it('nicht nutzbar: eine Kontrolle ohne Fotos geht trotzdem', async () => {
        const server = testServer()
        const oeffnen = vi.spyOn(indexedDB, 'open').mockImplementation(() => { throw new DOMException('gesperrt', 'InvalidStateError') })
        try {
            await appNeuStarten()
            await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] }, STAND)).resolves.toMatchObject({ kontrolle: { id: 9 } })
        } finally {
            oeffnen.mockRestore()
        }
        expect(server.kontrollen).toHaveLength(1)
    })
})

describe('Aufräumen beim Start', () => {
    const TAG = 24 * 60 * 60 * 1000
    afterEach(() => { vi.useRealTimers() })
    const spaeter = (tage: number) => vi.useFakeTimers({ toFake: ['Date'], now: Date.now() + tage * TAG })

    it('löscht nach 60 Tagen liegen gebliebene Entwürfe samt Fotos, auch Fotos ohne Eingaben', async () => {
        testServer()
        await e.speichereEntwurf({ ...await e.ladeEntwurf(55), eingaben: [beschaedigt] })
        await f.legeFotoAb(foto(), 55, 'L1')
        await f.legeFotoAb(foto(), 56, null)
        spaeter(59)
        await s.starteWareneingang()
        expect(await f.entwurfsFotos(55)).toHaveLength(1)
        spaeter(2)
        await s.starteWareneingang()
        expect((await e.ladeEntwurf(55)).eingaben).toEqual([])
        expect(await f.entwurfsFotos(55)).toEqual([])
        expect(await f.entwurfsFotos(56)).toEqual([])
    })
    /** Zwei Versuche ohne Antwort, 90 Tage alt. */
    async function alteVersuche(server: ReturnType<typeof testServer>) {
        await f.legeFotoAb(foto(), 55, 'L1')
        server.haengt = true
        for (const eingaben of [[beschaedigt], [{ ...beschaedigt, bemerkung: 'anders' }]]) {
            await expect(s.sendeKontrolle({ ...await e.ladeEntwurf(55), eingaben }, STAND)).rejects.toThrow()
        }
        const { gesendet } = await e.ladeEntwurf(55)
        expect(gesendet).toHaveLength(2)
        spaeter(90)
        return gesendet.map(v => VORGANG + v.eingabe.vorgangId)
    }
    it('löscht Abgeschicktes nach 60 Tagen, wenn der Server keinen der Versuche kennt', async () => {
        await alteVersuche(testServer())
        await s.starteWareneingang()
        expect(await e.ladeEntwurf(55)).toMatchObject({ eingaben: [], gesendet: [] })
        expect(await f.entwurfsFotos(55)).toEqual([])
    })
    it.each([
        ['Netzfehler', () => { throw new TypeError('Failed to fetch') }], ['401', () => json({}, 401)], ['403', () => json({}, 403)], ['500', () => json({}, 500)],
        ['404, das nicht vom Programm kommt', () => new Response('<h1>Not Found</h1>', { status: 404 })],
    ])('behält es bei %s zu nur einem der Versuche', async (_name, antwort) => {
        const server = testServer()
        const [, zweiter] = await alteVersuche(server)
        server.sonder.set(zweiter, antwort)
        await s.starteWareneingang()
        expect((await e.ladeEntwurf(55)).gesendet).toHaveLength(2)
        expect(await f.entwurfsFotos(55)).toHaveLength(1)
    })
    it('lässt Ungeklärtes und schon freigegebene Fotos liegen', async () => {
        const server = testServer()
        const entwurf = await verloreneAntwort(server)
        server.sonder.set(VORGANG + entwurf.vorgangId, () => json({}, 503))
        server.details.push(detail({ lieferung: lieferung({ id: 56 }) }))
        server.sonder.set('POST /api/wareneingang/kontrollen/9/fotos', () => json({}, 503))
        await f.legeFotoAb(foto(), 56, null)
        await s.sendeKontrolle(await e.ladeEntwurf(56), STAND)
        await vi.waitFor(() => expect(f.wartendeFotos()).toHaveLength(1))
        spaeter(90)
        await s.starteWareneingang()
        expect((await e.ladeEntwurf(55)).vorgangId).toBe(entwurf.vorgangId)
        expect(await f.entwurfsFotos(55)).toHaveLength(1)
        expect(f.wartendeFotos()).toHaveLength(1)
    })
})

describe('Fotos', () => {
    it('ein gerade gesperrter Vorgang (409) zählt nicht als abgewiesenes Foto', async () => {
        const server = testServer()
        server.sonder.set('POST /api/wareneingang/kontrollen/9/fotos', () => konflikt('WIRD_GESPEICHERT'))
        await f.legeFotoAb(foto(), 55, null)
        await s.sendeKontrolle(await e.ladeEntwurf(55), STAND)
        await vi.waitFor(() => expect(f.wartendeFotos()).toEqual([expect.objectContaining({ status: 'wartet', ohneNetz: true })]))
    })
    it('zeigt ein abgewiesenes Foto mit Grund und lädt es auf Wunsch mit derselben fotoId neu', async () => {
        const server = testServer()
        server.sonder.set('POST /api/wareneingang/kontrollen/9/fotos', () => new Response(JSON.stringify({ message: 'Das ist kein Bild.' }), { status: 400 }))
        const { id } = await f.legeFotoAb(foto(), 55, null)
        await s.sendeKontrolle(await e.ladeEntwurf(55), STAND)
        await vi.waitFor(() => expect(f.wartendeFotos()).toEqual([expect.objectContaining({ status: 'fehler', fehler: 'Das ist kein Bild.' })]))
        server.sonder.clear()
        await f.fotoErneutVersuchen(id)
        expect(server.fotos.map(x => x.fotoId)).toEqual([id])
        expect(f.wartendeFotos()).toEqual([])
    })
    it('gehören dem, der sie gemacht hat', async () => {
        testServer()
        await f.legeFotoAb(foto(), 55, null)
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++mitarbeiter }))
        expect(await f.entwurfsFotos(55)).toEqual([])
        expect((await e.ladeEntwurf(55)).eingaben).toEqual([])
    })
})
