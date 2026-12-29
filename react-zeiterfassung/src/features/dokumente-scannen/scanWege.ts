import type { NavigateFunction } from 'react-router-dom'
import type { ScanVorgabe } from './scanApi'

export const SCAN_SEITE = '/dokumente-scannen'

/** Adresse der Scan-Liste, auf Wunsch mit feststehender Art und festem Lieferanten. */
function scanAdresse({ art, lieferantId }: ScanVorgabe): string {
    const parameter = new URLSearchParams()
    if (art) parameter.set('art', art)
    if (lieferantId !== undefined) parameter.set('lieferantId', String(lieferantId))
    return parameter.size > 0 ? `${SCAN_SEITE}?${parameter}` : SCAN_SEITE
}

export function oeffneScanListe(navigate: NavigateFunction, vorgabe: ScanVorgabe = {}): void {
    navigate(scanAdresse(vorgabe), { state: { lieferantName: vorgabe.lieferantName } })
}

/** Öffnet einen Scan. „Zurück“ führt erst in die Liste, dann dorthin, wo der Nutzer hergekommen ist. */
export function oeffneScan(navigate: NavigateFunction, id: number): void {
    navigate(SCAN_SEITE)
    navigate(`${SCAN_SEITE}?scan=${id}`)
}

/**
 * Öffnet gleich die Kamera. Zwei Schritte im Verlauf: „Zurück“ aus der Kamera führt in die Liste,
 * noch einmal „Zurück“ dorthin, wo der Nutzer hergekommen ist.
 */
export function oeffneScanKamera(navigate: NavigateFunction, vorgabe: ScanVorgabe = {}): void {
    oeffneScanListe(navigate, vorgabe)
    navigate(scanAdresse(vorgabe), { state: { lieferantName: vorgabe.lieferantName, kamera: true } })
}
