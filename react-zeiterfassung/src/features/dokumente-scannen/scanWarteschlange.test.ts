import 'fake-indexeddb/auto'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { scan } from './testdaten'

type Modul = typeof import('./scanWarteschlange')
type Speicher = typeof import('./scanSpeicher')
let w: Modul
let speicher: Speicher

const anmelden = (id: number) => localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id, name: 'Max Mustermann' }))
const pdf = (name = 'Scan_1.pdf') => new File(['%PDF-1'], name, { type: 'application/pdf' })
const antwort = (status: number, json: unknown = {}) => new Response(JSON.stringify(json), { status })
const uploads = () => vi.mocked(fetch).mock.calls.filter(([url]) => String(url) === '/api/scans')

/** Neues Modul = App neu geöffnet. Die IndexedDB bleibt stehen, der Arbeitsspeicher ist leer. */
async function appNeuStarten() {
    w?.beendeScanUebertragung()
    if (speicher) (await speicher.oeffneScanDB()).close()
    vi.resetModules()
    w = await import('./scanWarteschlange')
    speicher = await import('./scanSpeicher')
}

beforeEach(async () => {
    indexedDB.deleteDatabase('dokument-scans')
    localStorage.clear()
    anmelden(7)
    vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('Failed to fetch') }))
    await appNeuStarten()
})
afterEach(async () => {
    w.beendeScanUebertragung()
    const db = await speicher.oeffneScanDB()
    db.close()
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
})

describe('Scan sichern und hochladen', () => {
    it('zeigt den Scan sofort und löscht ihn erst nach der Bestätigung vom Server', async () => {
        let antworte: (r: Response) => void = () => {}
        vi.mocked(fetch).mockReturnValue(new Promise(r => { antworte = r }))
        const fertig = vi.fn()
        w.beiHochgeladen(fertig)
        await w.legeScanAb(pdf(), null, { art: 'LIEFERSCHEIN', lieferantId: 3, lieferantName: 'Stahlhandel Muster' })
        expect(w.lokaleScans()).toHaveLength(1)
        expect(w.lokaleScans()[0]).toMatchObject({ dateiname: 'Scan_1.pdf', lieferantName: 'Stahlhandel Muster' })
        await vi.waitFor(() => expect(uploads()).toHaveLength(1))
        expect(await speicher.leseScans(7)).toHaveLength(1)

        antworte(antwort(200, scan({ id: 9, stand: 'WIRD_GELESEN' })))
        await vi.waitFor(() => expect(fertig).toHaveBeenCalledWith(expect.objectContaining({ id: 9 })))
        expect(w.lokaleScans()).toEqual([])
        expect(await speicher.leseScans(7)).toEqual([])

        const daten = uploads()[0][1]!.body as FormData
        expect((daten.get('datei') as File).name).toBe('Scan_1.pdf')
        expect(daten.get('art')).toBe('LIEFERSCHEIN')
        expect(daten.get('lieferantId')).toBe('3')
        expect(String(uploads()[0][0])).not.toContain('token')
    })

    it('übersteht das Schließen der App ohne Netz und lädt danach nacheinander hoch, ältester zuerst', async () => {
        await w.legeScanAb(pdf('eins.pdf'), null, {})
        await w.legeScanAb(pdf('zwei.pdf'), null, {})
        await vi.waitFor(() => expect(w.lokaleScans().every(s => s.status === 'wartet' && s.ohneNetz)).toBe(true))
        await appNeuStarten()
        expect(w.lokaleScans()).toEqual([])

        let gleichzeitig = 0
        let hoechstens = 0
        const namen: string[] = []
        vi.mocked(fetch).mockImplementation(async (_url, init) => {
            hoechstens = Math.max(hoechstens, ++gleichzeitig)
            namen.push(((init!.body as FormData).get('datei') as File).name)
            await new Promise(r => setTimeout(r, 5))
            gleichzeitig--
            return antwort(200, scan({ id: namen.length }))
        })
        await w.starteScanUebertragung()
        expect(namen).toEqual(['eins.pdf', 'zwei.pdf'])
        expect(hoechstens).toBe(1)
        expect(await speicher.leseScans(7)).toEqual([])
    })

    it('hält eine Anmeldeseite aus dem WLAN (200 ohne Scan) nicht für einen Erfolg', async () => {
        vi.mocked(fetch).mockImplementation(async () => new Response('<html>WLAN-Anmeldung</html>', { status: 200 }))
        await w.legeScanAb(pdf(), null, {})
        await w.uebertrageScans()
        expect(await speicher.leseScans(7)).toHaveLength(1)
        expect(w.lokaleScans()[0].status).toBe('wartet')
    })

    it('zeigt eine Ablehnung mit dem Satz vom Server und macht mit dem nächsten weiter', async () => {
        vi.mocked(fetch).mockResolvedValueOnce(antwort(403, { message: 'Rechnungen darfst du nicht scannen.' }))
            .mockResolvedValueOnce(antwort(200, scan({ id: 2 })))
        await speicher.speichereScan({ id: 'a', mitarbeiterId: 7, erstelltAm: 1, dateiname: 'a.pdf', typ: 'application/pdf', status: 'wartet', versuche: 0 }, new ArrayBuffer(4))
        await speicher.speichereScan({ id: 'b', mitarbeiterId: 7, erstelltAm: 2, dateiname: 'b.pdf', typ: 'application/pdf', status: 'wartet', versuche: 0 }, new ArrayBuffer(4))
        await w.starteScanUebertragung()
        expect(w.lokaleScans()).toEqual([expect.objectContaining({ id: 'a', status: 'fehler', fehler: 'Rechnungen darfst du nicht scannen.' })])

        // Von selbst wird ein abgelehnter Scan nicht noch einmal gesendet.
        await w.uebertrageScans()
        expect(uploads()).toHaveLength(2)
        vi.mocked(fetch).mockResolvedValueOnce(antwort(200, scan({ id: 3 })))
        await w.erneutVersuchen('a')
        expect(w.lokaleScans()).toEqual([])
    })

    it('löscht einen abgelehnten Scan samt Datei auf Wunsch', async () => {
        vi.mocked(fetch).mockImplementation(async () => antwort(400, { message: 'Datei nicht lesbar.' }))
        await w.legeScanAb(pdf(), null, {})
        await w.uebertrageScans()
        const { id } = w.lokaleScans()[0]
        await w.loescheLokalenScan(id)
        expect(w.lokaleScans()).toEqual([])
        expect(await speicher.leseDatei(id)).toBeUndefined()
    })

    it('meldet einen Scan, an dem der Server immer wieder scheitert, statt ewig zu warten', async () => {
        vi.mocked(fetch).mockImplementation(async () => antwort(500))
        await w.legeScanAb(pdf(), null, {})
        const start = Date.now()
        const uhr = vi.spyOn(Date, 'now').mockReturnValue(start)
        for (let i = 0; i < 25; i++) await w.uebertrageScans()
        // Viele Fehlversuche allein reichen nicht: Der Server darf auch einmal länger gestört sein.
        expect(w.lokaleScans()[0].status).toBe('wartet')
        uhr.mockReturnValue(start + 25 * 60 * 60 * 1000)
        await w.uebertrageScans()
        expect(w.lokaleScans()[0]).toMatchObject({ status: 'fehler', fehler: expect.stringContaining('erneut') })
    })

    it.each([502, 503, 504, 429])('wartet bei %i wie ohne Netz, auch über Tage, und lädt danach hoch', async status => {
        vi.mocked(fetch).mockImplementation(async () => antwort(status))
        await w.legeScanAb(pdf('eins.pdf'), null, {})
        await w.legeScanAb(pdf('zwei.pdf'), null, {})
        await w.uebertrageScans()
        const start = Date.now()
        const uhr = vi.spyOn(Date, 'now')
        vi.mocked(fetch).mockClear()
        for (let i = 0; i < 30; i++) {
            uhr.mockReturnValue(start + i * 60 * 60 * 1000)
            await w.uebertrageScans()
        }
        // Je Durchgang nur ein Versuch: Der zweite Scan käme genauso wenig durch.
        expect(uploads()).toHaveLength(30)
        expect(w.lokaleScans().map(s => [s.status, s.ohneNetz])).toEqual([['wartet', true], ['wartet', true]])
        expect((await speicher.leseScans(7)).map(s => s.versuche)).toEqual([0, 0])
        vi.mocked(fetch).mockImplementation(async () => antwort(200, scan({ id: 4 })))
        await w.uebertrageScans()
        expect(w.lokaleScans()).toEqual([])
    })
})

describe('Fremde Scans', () => {
    it('lädt Scans eines anderen Mitarbeiters nie unter dem neuen Namen hoch, behält sie aber', async () => {
        await w.legeScanAb(pdf(), null, {})
        await vi.waitFor(() => expect(w.lokaleScans()[0]?.ohneNetz).toBe(true))
        w.beendeScanUebertragung()
        expect(w.lokaleScans()).toEqual([])
        anmelden(8)
        vi.mocked(fetch).mockClear()
        await w.starteScanUebertragung()
        expect(fetch).not.toHaveBeenCalled()
        expect(w.lokaleScans()).toEqual([])
        expect(await speicher.leseScans(7)).toHaveLength(1)
    })

    it('hört auf, wenn mitten im Lauf jemand anders angemeldet ist, und meldet ihm nichts', async () => {
        const fertig = vi.fn()
        w.beiHochgeladen(fertig)
        vi.mocked(fetch).mockImplementation(async () => { anmelden(8); return antwort(200, scan()) })
        for (const id of ['a', 'b']) {
            await speicher.speichereScan({ id, mitarbeiterId: 7, erstelltAm: 1, dateiname: `${id}.pdf`, typ: 'application/pdf', status: 'wartet', versuche: 0 }, new ArrayBuffer(4))
        }
        await w.starteScanUebertragung()
        expect(uploads()).toHaveLength(1)
        // Der hochgeladene ist vom Handy weg, der andere wartet auf seinen Besitzer.
        expect(await speicher.leseScans(7)).toHaveLength(1)
        expect(fertig).not.toHaveBeenCalled()
        expect(w.lokaleScans()).toEqual([])
    })

    it('meldet auch einen direkt hochgeladenen Scan nicht dem Nächsten', async () => {
        vi.spyOn(IDBObjectStore.prototype, 'put').mockImplementation(() => { throw new DOMException('voll', 'QuotaExceededError') })
        vi.mocked(fetch).mockImplementation(async () => { anmelden(8); return antwort(200, scan()) })
        const fertig = vi.fn()
        w.beiHochgeladen(fertig)
        await w.legeScanAb(pdf(), null, {})
        expect(uploads()).toHaveLength(1)
        expect(fertig).not.toHaveBeenCalled()
    })

    it('hängt einen Fehler nach dem Wechsel weder dem Scan noch dem Nächsten an', async () => {
        vi.mocked(fetch).mockImplementation(async () => { anmelden(8); return antwort(403, { message: 'Das darfst du nicht.' }) })
        await speicher.speichereScan({ id: 'a', mitarbeiterId: 7, erstelltAm: 1, dateiname: 'a.pdf', typ: 'application/pdf', status: 'wartet', versuche: 0 }, new ArrayBuffer(4))
        await w.starteScanUebertragung()
        expect(await speicher.leseScans(7)).toEqual([expect.objectContaining({ id: 'a', status: 'wartet' })])
        expect(w.lokaleScans()).toEqual([])
    })
})

describe('Speicher voll', () => {
    const vollerSpeicher = () => vi.spyOn(IDBObjectStore.prototype, 'put').mockImplementation(() => { throw new DOMException('voll', 'QuotaExceededError') })

    it('lädt dann direkt hoch', async () => {
        vollerSpeicher()
        vi.mocked(fetch).mockResolvedValue(antwort(200, scan({ id: 5 })))
        const fertig = vi.fn()
        w.beiHochgeladen(fertig)
        await w.legeScanAb(pdf(), null, {})
        expect(fertig).toHaveBeenCalledWith(expect.objectContaining({ id: 5 }))
    })
    it('sagt klar Bescheid, wenn auch das nicht geht', async () => {
        vollerSpeicher()
        await expect(w.legeScanAb(pdf(), null, {})).rejects.toThrow(/Speicher auf deinem Handy ist voll/)
        await expect(w.legeScanAb(pdf(), null, {})).rejects.toBeInstanceOf(w.ScanNichtGespeichert)
    })
    it('nimmt nichts an, was der Server wegen der Größe ablehnt', async () => {
        const gross = pdf()
        Object.defineProperty(gross, 'size', { value: 26 * 1024 * 1024 })
        await expect(w.legeScanAb(gross, null, {})).rejects.toThrow(/25 MB/)
    })
})
