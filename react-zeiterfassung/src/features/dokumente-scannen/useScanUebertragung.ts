import { useEffect } from 'react'
import { beendeBeobachter, starteBeobachter } from './scanBeobachter'
import { beendeScanUebertragung, starteScanUebertragung, uebertrageScans } from './scanWarteschlange'
import { leereVorschauen } from './vorschauLader'

/** Lädt wartende Scans hoch und wartet auf das Lesen, solange die App offen ist, egal auf welcher Seite. */
export function useScanUebertragung(): void {
    useEffect(() => {
        void starteScanUebertragung()
        starteBeobachter()
        const weiter = () => { if (document.visibilityState === 'visible') void uebertrageScans() }
        window.addEventListener('online', weiter)
        document.addEventListener('visibilitychange', weiter)
        return () => {
            window.removeEventListener('online', weiter)
            document.removeEventListener('visibilitychange', weiter)
            beendeScanUebertragung()
            beendeBeobachter()
            leereVorschauen()
        }
    }, [])
}
