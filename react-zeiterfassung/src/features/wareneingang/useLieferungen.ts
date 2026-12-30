import { useCallback, useEffect, useRef, useState } from 'react'
import { fehlerSatz } from '../../lib/apiAnfrage'
import type { Lieferung } from './wareneingang'
import { ladeLieferungen } from './wareneingangApi'

const SUCHE_NACH_MS = 400
const ERSATZ = 'Die Lieferungen konnten nicht geladen werden.'

interface Stand {
    eintraege: Lieferung[]
    gesamt: number
    /** Wie viele Seiten schon da sind. */
    seiten: number
}

/** Offene Lieferungen: Suche auf dem Server, seitenweise nachgeladen. Späte Antworten alter Abfragen verfallen. */
export function useLieferungen() {
    const [suche, setSuche] = useState('')
    const [stand, setStand] = useState<Stand | null>(null)
    const [fehler, setFehler] = useState<string | null>(null)
    const [laedtMehr, setLaedtMehr] = useState(false)
    const abfrage = useRef(0)

    /** Antworten, die noch unterwegs sind, zählen nicht mehr. */
    const verwerfe = useCallback(() => { abfrage.current++ }, [])

    const lade = useCallback((begriff: string): Promise<void> => {
        const nummer = ++abfrage.current
        return ladeLieferungen(begriff.trim(), 0).then(
            seite => {
                if (abfrage.current !== nummer) return
                setFehler(null)
                setStand({ ...seite, seiten: 1 })
            },
            (f: unknown) => { if (abfrage.current === nummer) setFehler(fehlerSatz(f, ERSATZ)) },
        )
    }, [])

    useEffect(() => {
        const id = setTimeout(() => void lade(suche), suche ? SUCHE_NACH_MS : 0)
        return () => {
            clearTimeout(id)
            verwerfe()
        }
    }, [suche, lade, verwerfe])

    /** @returns der Satz für den Nutzer, wenn es nicht geklappt hat */
    const mehrLaden = useCallback((): Promise<string | null> => {
        const nummer = abfrage.current
        setLaedtMehr(true)
        return ladeLieferungen(suche.trim(), stand?.seiten ?? 0).then(
            seite => {
                if (abfrage.current === nummer) setStand(alt => {
                    const bekannt = new Set(alt?.eintraege.map(l => l.id))
                    return { eintraege: [...alt?.eintraege ?? [], ...seite.eintraege.filter(l => !bekannt.has(l.id))], gesamt: seite.gesamt, seiten: (alt?.seiten ?? 0) + 1 }
                })
                return null
            },
            (f: unknown) => fehlerSatz(f, ERSATZ),
        ).finally(() => setLaedtMehr(false))
    }, [suche, stand?.seiten])

    return { suche, setSuche, stand, fehler, laedtMehr, mehrLaden, neuLaden: useCallback(() => void lade(suche), [lade, suche]) }
}
