import { useEffect, useState } from 'react'
import { useToast } from '../components/ui/toast'

/** Wartezeit nach dem letzten Tastendruck, bevor die Suche zum Server geht. */
const SUCHE_NACH_MS = 500
/** Kürzere Suchbegriffe lösen keine Suche aus, die Liste bleibt stehen. */
const MINDEST_ZEICHEN = 2

/**
 * Liste mit Suchfeld für die Handy-App (Projekte, Anfragen, Kunden): ohne
 * Suchbegriff einmal `laden('')`, mit Suchbegriff ab zwei Zeichen entprellt
 * `laden(suche)`. Späte Antworten einer älteren Abfrage werden verworfen,
 * Fehler als Toast gemeldet. `laden` muss stabil sein (Modulfunktion).
 */
export function useSuchListe<T>(laden: (suche: string) => Promise<T[]>, fehlertext: string) {
    const toast = useToast()
    const [eintraege, setEintraege] = useState<T[]>([])
    const [laedt, setLaedt] = useState(true)
    const [suche, setSuche] = useState('')

    useEffect(() => {
        let aktuell = true
        const abfragen = () => {
            setLaedt(true)
            laden(suche)
                .then(daten => { if (aktuell) setEintraege(daten) })
                .catch(() => { if (aktuell) toast.error(fehlertext) })
                .finally(() => { if (aktuell) setLaedt(false) })
        }
        if (suche && suche.length < MINDEST_ZEICHEN) {
            // Lief beim Kürzen noch eine Suche, deren Antwort jetzt verworfen wird,
            // darf der Ladekreis nicht stehen bleiben. Als Promise-Kette, nicht
            // synchron im Effekt (React-Compiler-Lint).
            Promise.resolve().then(() => { if (aktuell) setLaedt(false) })
            return () => { aktuell = false }
        }
        const id = window.setTimeout(abfragen, suche ? SUCHE_NACH_MS : 0)
        return () => { aktuell = false; window.clearTimeout(id) }
    }, [suche, laden, fehlertext, toast])

    return { eintraege, laedt, suche, setSuche }
}
