import { useEffect } from 'react'
import { useUebertragung } from '../../hooks/useUebertragung'
import { beendeBeobachter, starteBeobachter } from './scanBeobachter'
import { beendeScanUebertragung, starteScanUebertragung, uebertrageScans } from './scanWarteschlange'
import { leereVorschauen } from './vorschauLader'

const SCANS = { starte: starteScanUebertragung, uebertrage: uebertrageScans, beende: beendeScanUebertragung }

/** Lädt wartende Scans hoch und wartet auf das Lesen, solange die App offen ist, egal auf welcher Seite. */
export function useScanUebertragung(): void {
    useUebertragung(SCANS)
    useEffect(() => {
        starteBeobachter()
        return () => {
            beendeBeobachter()
            leereVorschauen()
        }
    }, [])
}
