import { useEffect } from 'react'
import { useGemerkterStand } from '../../hooks/useGemerkterStand'
import type { ScanRechte } from './scan'
import { ladeRechte } from './scanApi'
import { beiErgebnis } from './scanBeobachter'

/**
 * Was der Nutzer scannen darf. `null` heißt „noch nicht bekannt“, nicht „darf nichts“. Die
 * Prüfung macht in jedem Fall der Server.
 */
export function useScanRechte(): ScanRechte | null {
    const { stand, neuLaden } = useGemerkterStand('scan_rechte', ladeRechte)
    // Die Zahl der nicht angenommenen Scans auf der Startseite zieht nach.
    useEffect(() => beiErgebnis(({ fertig }) => { if (fertig.some(s => s.stand === 'NICHT_ERLAUBT')) neuLaden() }), [neuLaden])
    return stand
}
