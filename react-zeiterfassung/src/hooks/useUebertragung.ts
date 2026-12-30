import { useEffect } from 'react'

interface Uebertragung {
    starte: () => Promise<void>
    uebertrage: () => Promise<void>
    beende: () => void
}

/** Lädt Wartendes hoch, solange die App offen ist: beim Öffnen, sobald Netz da ist und beim Zurückkehren. */
export function useUebertragung({ starte, uebertrage, beende }: Uebertragung): void {
    useEffect(() => {
        void starte()
        const weiter = () => { if (document.visibilityState === 'visible') void uebertrage() }
        window.addEventListener('online', weiter)
        document.addEventListener('visibilitychange', weiter)
        return () => {
            window.removeEventListener('online', weiter)
            document.removeEventListener('visibilitychange', weiter)
            beende()
        }
    }, [starte, uebertrage, beende])
}
