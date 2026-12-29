import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate, useNavigationType } from 'react-router-dom'
import type { ScannerHandle } from '../../components/ScannerModal'
import { releaseCameraStream } from '../../services/cameraStreamService'

interface KameraState { kamera?: boolean }

/**
 * Die Kamera ist ein eigener Schritt im Verlauf: „Zurück“ schließt sie und führt in die Liste.
 * Sie öffnet sich nur, wenn jemand gerade dorthin getippt hat. Lädt iOS die App neu, weil der
 * Speicher knapp war, bleibt sie zu. Sonst ginge das im Kreis.
 */
export function useScanKamera() {
    const navigate = useNavigate()
    const ort = useLocation()
    const herkunft = useNavigationType()
    const scannerRef = useRef<ScannerHandle>(null)
    const kameraSchritt = !!(ort.state as KameraState | null)?.kamera
    const frischGetippt = kameraSchritt && herkunft === 'PUSH'
    const [offen, setOffen] = useState(frischGetippt)
    const [gesehen, setGesehen] = useState(ort.key)
    if (gesehen !== ort.key) {
        setGesehen(ort.key)
        if (frischGetippt) setOffen(true)
    }

    const alsSchritt = useCallback(() => {
        navigate(ort.pathname + ort.search, { state: { ...(ort.state as object | null), kamera: true } })
    }, [navigate, ort.pathname, ort.search, ort.state])

    // Stand für Rückrufe, die länger leben als ein Rendern: Der Router zeichnet bei „Zurück“ schon
    // neu, bevor unser eigener popstate-Empfänger dran ist, und die Rückfrage im Scanner wartet.
    const aktuell = useRef({ kameraSchritt, alsSchritt })
    useEffect(() => { aktuell.current = { kameraSchritt, alsSchritt } }, [kameraSchritt, alsSchritt])

    // Ein 4K-Kamerabild im Hintergrund bringt das iPhone an die Speichergrenze: immer ganz stoppen.
    useEffect(() => {
        if (offen) return () => releaseCameraStream()
    }, [offen])

    const schliessen = useCallback(() => {
        setOffen(false)
        if (aktuell.current.kameraSchritt) navigate(-1)
    }, [navigate])

    useEffect(() => {
        if (!offen) return
        const zurueckGetippt = () => {
            const scanner = scannerRef.current
            if (!scanner?.hatSeiten()) {
                setOffen(false)
                return
            }
            // Aufgenommene Seiten nie still verlieren: Schritt wiederherstellen und nachfragen.
            aktuell.current.alsSchritt()
            scanner.schliessen()
        }
        window.addEventListener('popstate', zurueckGetippt)
        return () => window.removeEventListener('popstate', zurueckGetippt)
    }, [offen])

    return { offen, oeffnen: alsSchritt, schliessen, scannerRef }
}
