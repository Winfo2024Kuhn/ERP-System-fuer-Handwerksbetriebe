import { dateiSpeicher, type WartendeDatei } from '../../services/dateiSpeicher'
import type { ScanVorgabe } from './scanApi'

/** Ein Scan, der noch zum Server muss, in der IndexedDB des Handys. */
export interface GespeicherterScan extends ScanVorgabe, WartendeDatei {
    /** Kleines JPEG der ersten Seite für die Karte in der Liste. */
    vorschau?: ArrayBuffer
}

const speicher = dateiSpeicher<GespeicherterScan>('dokument-scans', 'scans')

export const oeffneScanDB = speicher.oeffne
export const speichereScan = speicher.speichere
export const leseScans = speicher.lese
export const leseDatei = speicher.leseDatei
export const aktualisiereScan = speicher.aktualisiere
export const loescheScan = speicher.loesche
