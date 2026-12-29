import { useCallback, useEffect, useState } from 'react'
import { oeffneBuchungsDB } from '../../services/buchungsWarteschlange'
import { meinCacheSchluessel } from '../../services/meinCache'
import type { ScanRechte } from './scan'
import { ladeRechte } from './scanApi'
import { beiErgebnis } from './scanBeobachter'

/** Zuletzt bekannte Rechte vom Handy, damit die Kachel auch ohne Netz da ist. */
async function gemerkteRechte(): Promise<ScanRechte | null> {
    const schluessel = meinCacheSchluessel('scan_rechte')
    if (!schluessel) return null
    return ((await (await oeffneBuchungsDB()).get('master_data', schluessel))?.value as ScanRechte | undefined) ?? null
}

async function merkeRechte(rechte: ScanRechte): Promise<void> {
    const key = meinCacheSchluessel('scan_rechte')
    if (key) await (await oeffneBuchungsDB()).put('master_data', { key, value: rechte })
}

/**
 * Was der Nutzer scannen darf: erst der gemerkte Stand, dann der vom Server. `null` heißt
 * „noch nicht bekannt“, nicht „darf nichts“. Die Prüfung macht in jedem Fall der Server.
 */
export function useScanRechte(): ScanRechte | null {
    const [rechte, setRechte] = useState<ScanRechte | null>(null)

    const lade = useCallback(() => {
        ladeRechte()
            .then(neu => {
                setRechte(neu)
                return merkeRechte(neu)
            })
            // Ohne Netz bleibt der gemerkte Stand stehen. Dafür braucht es keine Meldung.
            .catch(fehler => console.warn('[Scan] Rechte nicht aktuell:', fehler instanceof Error ? fehler.name : 'unbekannt'))
    }, [])

    useEffect(() => {
        gemerkteRechte()
            .then(gemerkt => { if (gemerkt) setRechte(aktuell => aktuell ?? gemerkt) })
            .catch(() => undefined)
        lade()
        const sichtbar = () => { if (document.visibilityState === 'visible') lade() }
        document.addEventListener('visibilitychange', sichtbar)
        // Die Zahl der nicht angenommenen Scans auf der Startseite zieht nach.
        const abmelden = beiErgebnis(({ fertig }) => { if (fertig.some(s => s.stand === 'NICHT_ERLAUBT')) lade() })
        return () => {
            document.removeEventListener('visibilitychange', sichtbar)
            abmelden()
        }
    }, [lade])

    return rechte
}
