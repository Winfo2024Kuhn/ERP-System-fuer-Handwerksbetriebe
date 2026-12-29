import { leseFehlermeldung } from '../../lib/apiFehler'
import type { BelegPositionen } from './positionen'
import type { Scan, ScanAufteilung, ScanRechte, ScanSeite } from './scan'

export const SCANS_JE_SEITE = 25
const KEIN_NETZ = 'Keine Verbindung. Bitte versuch es noch einmal, sobald du Netz hast.'

/** Fehler mit fertigem Satz für den Nutzer. `status` 0 = keine Verbindung. */
export class ScanFehler extends Error {
    readonly status: number
    constructor(message: string, status: number) {
        super(message)
        this.name = 'ScanFehler'
        this.status = status
    }
}

async function anfrage(adresse: string, ersatz: string, init?: RequestInit): Promise<Response> {
    let res: Response
    try {
        res = await fetch(adresse, init)
    } catch {
        throw new ScanFehler(KEIN_NETZ, 0)
    }
    if (!res.ok) throw new ScanFehler(await leseFehlermeldung(res, ersatz), res.status)
    return res
}

/** Im Gäste-WLAN antwortet oft eine Anmeldeseite mit 200. Das ist keine Antwort vom Programm. */
async function alsJson<T>(res: Response, passt: (daten: T) => boolean): Promise<T> {
    const daten = await res.json().catch(() => null) as T | null
    if (daten === null || !passt(daten)) throw new ScanFehler(KEIN_NETZ, 0)
    return daten
}

const istScan = (daten: Scan) => typeof daten?.id === 'number'

export async function ladeRechte(): Promise<ScanRechte> {
    const res = await anfrage('/api/scans/rechte', 'Deine Rechte konnten nicht geladen werden.')
    return alsJson<ScanRechte>(res, d => typeof d?.darfScannen === 'boolean' && Array.isArray(d.arten))
}

export async function ladeScans(seite: number): Promise<ScanSeite> {
    const res = await anfrage(`/api/scans?page=${seite}&size=${SCANS_JE_SEITE}`, 'Deine Scans konnten nicht geladen werden.')
    return alsJson<ScanSeite>(res, d => Array.isArray(d?.eintraege))
}

export async function ladeScan(id: number): Promise<Scan> {
    return alsJson(await anfrage(`/api/scans/${id}`, 'Der Scan konnte nicht geladen werden.'), istScan)
}

export interface ScanAenderung {
    art: string
    lieferantId: number | null
    aufteilung: ScanAufteilung
    /** Fassung, die der Nutzer vor sich hatte. Weicht sie ab, antwortet der Server mit 409. */
    version: number
}

export async function speichereAenderung(id: number, aenderung: ScanAenderung): Promise<Scan> {
    const res = await anfrage(`/api/scans/${id}`, 'Die Angaben konnten nicht gespeichert werden.', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(aenderung),
    })
    return alsJson(res, istScan)
}

export async function markiereGesehen(id: number): Promise<void> {
    await anfrage(`/api/scans/${id}/gesehen`, 'Die Meldung konnte nicht geschlossen werden.', { method: 'POST' })
}

export async function ladeVorschau(id: number): Promise<Blob> {
    return (await anfrage(`/api/scans/${id}/vorschau`, 'Vorschau nicht verfügbar.')).blob()
}

const POSITIONEN = (id: number) => `/api/buchhaltung/mobile/belege/${id}`

export async function ladePositionen(id: number): Promise<BelegPositionen> {
    if (!Number.isInteger(id)) throw new ScanFehler('Diesen Scan gibt es nicht.', 404)
    const res = await anfrage(POSITIONEN(id), 'Die Positionen konnten nicht geladen werden.')
    return alsJson<BelegPositionen>(res, d => Array.isArray(d?.positionen))
}

export async function speicherePositionen(id: number, firmaPositionIds: number[]): Promise<void> {
    await anfrage(`${POSITIONEN(id)}/positionen`, 'Die Auswahl konnte nicht gespeichert werden.', {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ firmaPositionIds }),
    })
}

export interface ScanVorgabe {
    art?: string
    lieferantId?: number
    lieferantName?: string
}

/** So lange darf ein einzelner Upload dauern, bevor er als „kein Netz“ gilt und später neu startet. */
const UPLOAD_ZEITLIMIT_MS = 120_000

export async function ladeHoch(datei: File, vorgabe: ScanVorgabe): Promise<Scan> {
    const formular = new FormData()
    formular.append('datei', datei)
    if (vorgabe.art) formular.append('art', vorgabe.art)
    if (vorgabe.lieferantId !== undefined) formular.append('lieferantId', String(vorgabe.lieferantId))
    const abbruch = new AbortController()
    const zeitlimit = setTimeout(() => abbruch.abort(), UPLOAD_ZEITLIMIT_MS)
    try {
        const res = await anfrage('/api/scans', 'Der Scan wurde nicht angenommen.', { method: 'POST', body: formular, signal: abbruch.signal })
        return await alsJson(res, istScan)
    } catch (fehler) {
        // Das Gateway weist zu große Dateien ohne lesbaren Text ab.
        if (fehler instanceof ScanFehler && fehler.status === 413) throw new ScanFehler('Die Datei ist zu groß. Erlaubt sind 25 MB.', 413)
        throw fehler
    } finally {
        clearTimeout(zeitlimit)
    }
}
