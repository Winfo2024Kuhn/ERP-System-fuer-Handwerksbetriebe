import { useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { useToast } from '../../components/ui/toast'
import { hinweisBraucht, hinweisFertig, SCAN_HINWEIS, standAnzeige, type Scan } from './scan'
import { beiErgebnis, istScanSeiteOffen } from './scanBeobachter'
import { oeffneScan, oeffneScanListe } from './scanWege'
import { useScanUebertragung } from './useScanUebertragung'

const SCAN_FERTIG = 'scan-fertig'

/**
 * Läuft in der ganzen App mit, solange jemand angemeldet ist: lädt Scans hoch, wartet auf das
 * Lesen und sagt auf jeder anderen Seite Bescheid. Nie als Dialog, damit z. B. eine Zeitbuchung
 * nicht unterbrochen wird. Zeichnet selbst nichts.
 */
export function ScanImHintergrund() {
    const navigate = useNavigate()
    const toast = useToast()
    useScanUebertragung()

    useEffect(() => {
        // Was gerade als Hinweis dasteht. Kommt etwas dazu, wird daraus eine Zahl statt eines Stapels.
        const fertige = new Map<number, Scan>()
        const offene = new Map<number, Scan>()
        const abmelden = beiErgebnis(({ fertig, weg }) => {
            if (istScanSeiteOffen()) return
            weg.forEach(id => offene.delete(id))
            const [ruhig, braucht] = [fertig.filter(s => standAnzeige(s).ton === 'ruhig'), fertig.filter(s => standAnzeige(s).ton !== 'ruhig')]
            if (ruhig.length > 0) {
                ruhig.forEach(s => fertige.set(s.id, s))
                toast.success(hinweisFertig([...fertige.values()]), { schluessel: SCAN_FERTIG, onSchliessen: () => fertige.clear() })
            }
            if (braucht.length > 0) {
                braucht.forEach(s => offene.set(s.id, s))
                const scans = [...offene.values()]
                const abgelehnt = scans.length === 1 && scans[0].stand === 'NICHT_ERLAUBT'
                toast[abgelehnt ? 'error' : 'warning'](hinweisBraucht(scans), {
                    schluessel: SCAN_HINWEIS,
                    aktion: { label: 'Ansehen', onClick: () => scans.length === 1 ? oeffneScan(navigate, scans[0].id) : oeffneScanListe(navigate) },
                    onSchliessen: () => offene.clear(),
                })
            }
        })
        return abmelden
    }, [navigate, toast])

    // Nach dem Abmelden gehen die Hinweise niemanden mehr etwas an.
    useEffect(() => () => {
        toast.schliesse(SCAN_FERTIG)
        toast.schliesse(SCAN_HINWEIS)
    }, [toast])

    return null
}
