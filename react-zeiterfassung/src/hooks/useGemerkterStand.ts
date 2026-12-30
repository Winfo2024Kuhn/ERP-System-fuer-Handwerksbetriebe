import { useCallback, useEffect, useState } from 'react'
import { oeffneBuchungsDB } from '../services/buchungsWarteschlange'
import { meinCacheSchluessel, type MeinCacheArt } from '../services/meinCache'

async function leseGemerktes<T>(art: MeinCacheArt): Promise<T | null> {
    const schluessel = meinCacheSchluessel(art)
    if (!schluessel) return null
    return ((await (await oeffneBuchungsDB()).get('master_data', schluessel))?.value as T | undefined) ?? null
}

async function merke<T>(art: MeinCacheArt, value: T): Promise<void> {
    const key = meinCacheSchluessel(art)
    if (key) await (await oeffneBuchungsDB()).put('master_data', { key, value })
}

/**
 * Kleiner Stand vom Server, der auch ohne Netz da sein soll (Rechte, Zahlen auf Kacheln): erst der
 * auf dem Handy gemerkte, dann der vom Server, neu beim Zurückkehren in die App. `null` heißt „noch
 * nicht bekannt“. `lade` muss stabil sein (Modulfunktion).
 */
export function useGemerkterStand<T>(art: MeinCacheArt, lade: () => Promise<T>): { stand: T | null; neuLaden: () => void } {
    const [stand, setStand] = useState<T | null>(null)

    const neuLaden = useCallback(() => {
        lade()
            .then(neu => {
                setStand(neu)
                return merke(art, neu)
            })
            // Ohne Netz bleibt der gemerkte Stand stehen. Dafür braucht es keine Meldung.
            .catch(fehler => console.warn(`[${art}] Stand nicht aktuell:`, fehler instanceof Error ? fehler.name : 'unbekannt'))
    }, [art, lade])

    useEffect(() => {
        leseGemerktes<T>(art)
            .then(gemerkt => { if (gemerkt) setStand(aktuell => aktuell ?? gemerkt) })
            .catch(() => undefined)
        neuLaden()
        const sichtbar = () => { if (document.visibilityState === 'visible') neuLaden() }
        document.addEventListener('visibilitychange', sichtbar)
        return () => document.removeEventListener('visibilitychange', sichtbar)
    }, [art, neuLaden])

    return { stand, neuLaden }
}
