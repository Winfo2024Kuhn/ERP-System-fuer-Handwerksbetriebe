import { useCallback, useEffect, useRef, useState } from 'react'
import { mischeErsteSeite, mischeScans, scanTitel, standAnzeige, type Scan } from './scan'
import { ApiFehler } from '../../lib/apiAnfrage'
import { ladeScan, ladeScans, SCANS_JE_SEITE } from './scanApi'
import { beiErgebnis, meldeStand, scanSeiteOffen } from './scanBeobachter'
import { beiHochgeladen } from './scanWarteschlange'

const fehlerText = (fehler: unknown) => fehler instanceof ApiFehler ? fehler.message : 'Deine Scans konnten nicht geladen werden.'

/** Eigene Scans vom Server: laden, nachladen und auf dem Laufenden halten. */
export function useScanListe() {
    const [scans, setScans] = useState<Scan[]>([])
    const [geladen, setGeladen] = useState(false)
    const [hatMehr, setHatMehr] = useState(false)
    const [laedtMehr, setLaedtMehr] = useState(false)
    const [fehler, setFehler] = useState<string | null>(null)
    /** Für VoiceOver: was sich gerade geändert hat. */
    const [ansage, setAnsage] = useState('')
    /** Nicht angenommene Scans, deren Meldung noch gezeigt werden muss, der Reihe nach. */
    const [meldungen, setMeldungen] = useState<Scan[]>([])
    /** Steigt bei jeder Änderung auf diesem Handy. Eine ältere Antwort darf sie nicht zurückdrehen. */
    const fassung = useRef(0)
    const ersteSeiteDa = useRef(false)
    const montiert = useRef(false)

    const uebernehme = useCallback((scan: Scan) => {
        fassung.current++
        setScans(alt => mischeScans(alt, [scan]))
        // Eine offene Meldung zeigt immer die neueste Fassung oder verschwindet, sobald der Scan angenommen ist.
        setMeldungen(alt => alt.flatMap(s => s.id !== scan.id ? [s] : scan.stand === 'NICHT_ERLAUBT' ? [scan] : []))
        meldeStand([scan])
    }, [])

    const entferne = useCallback((id: number) => {
        fassung.current++
        setScans(alt => alt.filter(s => s.id !== id))
        setMeldungen(alt => alt.filter(s => s.id !== id))
    }, [])

    /**
     * Holt den neuesten Stand eines einzelnen Scans. Gibt es ihn nicht mehr, verschwindet er.
     * Klappt es nicht, kommt der Satz für den Nutzer zurück, sonst null.
     */
    const aktualisiere = useCallback((id: number): Promise<string | null> => ladeScan(id).then(scan => {
        uebernehme(scan)
        return null
    }, (f: unknown) => {
        if (!(f instanceof ApiFehler)) return 'Der Scan konnte nicht geladen werden.'
        if (f.status !== 404) return f.message
        entferne(id)
        return 'Diesen Scan gibt es nicht mehr.'
    }), [uebernehme, entferne])

    // Nach „WIRD_GELESEN“ fragt der Beobachter für die ganze App, die Liste hört nur zu.
    useEffect(() => {
        const zu = scanSeiteOffen()
        const abmelden = [
            beiHochgeladen(uebernehme),
            beiErgebnis(({ fertig, weg }) => {
                fassung.current++
                setScans(alt => mischeScans(alt.filter(s => !weg.includes(s.id)), fertig))
                if (fertig.length === 0) return
                setAnsage(fertig.map(s => `${scanTitel(s)}: ${standAnzeige(s).text}`).join('. '))
                const abgelehnt = fertig.filter(s => s.stand === 'NICHT_ERLAUBT')
                if (abgelehnt.length > 0) setMeldungen(alt => [...alt, ...abgelehnt])
            }),
        ]
        return () => {
            zu()
            abmelden.forEach(ab => ab())
        }
    }, [uebernehme])

    const neuLaden = useCallback((): Promise<void> => {
        const stand = fassung.current
        return ladeScans(0)
            .then(seite => {
                // Nach dem Verlassen der Seite meldet der Beobachter das Ergebnis, nicht diese Antwort.
                if (!montiert.current) return
                setFehler(null)
                const ueberholt = fassung.current !== stand
                setScans(alt => ueberholt ? mischeScans(seite.eintraege, alt) : mischeErsteSeite(alt, seite.eintraege, seite.hatMehr))
                const zumErstenMal = !ersteSeiteDa.current
                ersteSeiteDa.current = true
                setHatMehr(alt => seite.hatMehr && (zumErstenMal || alt))
                meldeStand(seite.eintraege)
            })
            .catch((f: unknown) => setFehler(fehlerText(f)))
            .finally(() => setGeladen(true))
    }, [])

    useEffect(() => {
        montiert.current = true
        void neuLaden()
        const wiederDa = () => { if (document.visibilityState === 'visible') void neuLaden() }
        document.addEventListener('visibilitychange', wiederDa)
        window.addEventListener('online', wiederDa)
        return () => {
            montiert.current = false
            document.removeEventListener('visibilitychange', wiederDa)
            window.removeEventListener('online', wiederDa)
        }
    }, [neuLaden])

    const mehrLaden = useCallback(async () => {
        setLaedtMehr(true)
        try {
            let bekannt = scans
            let seite = Math.floor(scans.length / SCANS_JE_SEITE)
            // Kam inzwischen Neues dazu, hat sich alles verschoben: weiter, bis wirklich Älteres kommt.
            for (;;) {
                const antwort = await ladeScans(seite++)
                const danach = mischeScans(bekannt, antwort.eintraege)
                if (danach.length > bekannt.length || !antwort.hatMehr) {
                    setScans(alt => mischeScans(antwort.eintraege, alt))
                    setHatMehr(antwort.hatMehr)
                    return
                }
                bekannt = danach
            }
        } finally {
            setLaedtMehr(false)
        }
    }, [scans])

    const meldungSpaeter = useCallback((id: number) => setMeldungen(alt => alt.filter(s => s.id !== id)), [])
    const zeigeMeldung = useCallback((scan: Scan) => setMeldungen(alt => [scan, ...alt.filter(s => s.id !== scan.id)]), [])

    return { scans, geladen, hatMehr, laedtMehr, fehler, ansage, meldung: meldungen[0] ?? null, neuLaden, mehrLaden, uebernehme, aktualisiere, entferne, zeigeMeldung, meldungSpaeter }
}
