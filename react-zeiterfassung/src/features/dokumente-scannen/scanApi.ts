import { alsJson, anfrage, ApiFehler, ladeDateiHoch } from '../../lib/apiAnfrage'
import type { BelegPositionen } from './positionen'
import type { Scan, ScanAufteilung, ScanRechte, ScanSeite } from './scan'

export const SCANS_JE_SEITE = 25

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
    if (!Number.isInteger(id)) throw new ApiFehler('Diesen Scan gibt es nicht.', 404)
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

export async function ladeHoch(datei: File, vorgabe: ScanVorgabe): Promise<Scan> {
    const formular = new FormData()
    formular.append('datei', datei)
    if (vorgabe.art) formular.append('art', vorgabe.art)
    if (vorgabe.lieferantId !== undefined) formular.append('lieferantId', String(vorgabe.lieferantId))
    return ladeDateiHoch('/api/scans', 'Der Scan wurde nicht angenommen.', formular, istScan)
}
