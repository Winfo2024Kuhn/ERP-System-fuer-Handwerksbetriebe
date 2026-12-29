import { openDB, type DBSchema, type IDBPDatabase } from 'idb'
import type { ScanVorgabe } from './scanApi'

/**
 * Scans, die noch zum Server müssen, in der IndexedDB des Handys.
 *
 * Eigene Datenbank statt eines weiteren Stores in `zeiterfassung-db`: Ein noch laufender alter
 * Service Worker hält jene Datenbank offen und würde das Anheben ihrer Version blockieren. Dann
 * stünden auch die Buchungen still.
 *
 * Die Datei liegt getrennt von den Angaben, damit das Auflisten nie große PDFs in den Speicher
 * holt. Gespeichert wird als ArrayBuffer, nicht als Blob: ältere iPhones legen Blobs in der
 * IndexedDB nicht zuverlässig ab.
 */
export interface GespeicherterScan extends ScanVorgabe {
    id: string
    /** Wer gescannt hat. Ein Scan geht nie unter einem anderen Namen raus. */
    mitarbeiterId: number
    erstelltAm: number
    dateiname: string
    typ: string
    status: 'wartet' | 'fehler'
    fehler?: string
    /** Versuche, die am Server gescheitert sind (nicht am Netz). */
    versuche: number
    /** Wann der Server zum ersten Mal an diesem Scan gescheitert ist. */
    ersterServerfehlerAm?: number
    /** Kleines JPEG der ersten Seite für die Karte in der Liste. */
    vorschau?: ArrayBuffer
}

interface ScanDB extends DBSchema {
    scans: { key: string; value: GespeicherterScan }
    dateien: { key: string; value: ArrayBuffer }
}

let verbindung: Promise<IDBPDatabase<ScanDB>> | undefined

export function oeffneScanDB(): Promise<IDBPDatabase<ScanDB>> {
    verbindung ??= openDB<ScanDB>('dokument-scans', 1, {
        upgrade(db) {
            db.createObjectStore('scans', { keyPath: 'id' })
            db.createObjectStore('dateien')
        },
        // iOS beendet Verbindungen im Hintergrund: beim nächsten Zugriff neu öffnen.
        terminated() { verbindung = undefined },
    }).catch(fehler => {
        verbindung = undefined
        throw fehler
    })
    return verbindung
}

/** Angaben und Datei in einem Schritt: entweder ist beides gesichert oder nichts. */
export async function speichereScan(scan: GespeicherterScan, datei: ArrayBuffer): Promise<void> {
    const db = await oeffneScanDB()
    const tx = db.transaction(['scans', 'dateien'], 'readwrite')
    try {
        await Promise.all([tx.objectStore('scans').put(scan), tx.objectStore('dateien').put(datei, scan.id), tx.done])
    } catch (fehler) {
        tx.done.catch(() => undefined)
        throw fehler
    }
}

/** Scans eines Mitarbeiters, ältester zuerst. */
export async function leseScans(mitarbeiterId: number): Promise<GespeicherterScan[]> {
    const alle = await (await oeffneScanDB()).getAll('scans')
    return alle.filter(s => s.mitarbeiterId === mitarbeiterId)
        .sort((a, b) => a.erstelltAm - b.erstelltAm || a.id.localeCompare(b.id))
}

export async function leseDatei(id: string): Promise<ArrayBuffer | undefined> {
    return (await oeffneScanDB()).get('dateien', id)
}

export async function aktualisiereScan(scan: GespeicherterScan): Promise<void> {
    await (await oeffneScanDB()).put('scans', scan)
}

export async function loescheScan(id: string): Promise<void> {
    const tx = (await oeffneScanDB()).transaction(['scans', 'dateien'], 'readwrite')
    await Promise.all([tx.objectStore('scans').delete(id), tx.objectStore('dateien').delete(id), tx.done])
}
