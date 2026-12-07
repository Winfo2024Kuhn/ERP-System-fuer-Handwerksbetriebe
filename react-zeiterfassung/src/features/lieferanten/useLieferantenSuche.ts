import { useEffect, useState } from 'react'
import { useToast } from '../../components/ui/toast'
import { OfflineService } from '../../services/OfflineService'
import { zuLieferanten, type Lieferant } from './lieferant'

/** Wartezeit nach dem letzten Tastendruck, bevor die Suche zum Server geht. */
const SUCHE_NACH_MS = 500
/** Kürzere Suchbegriffe lösen keine Suche aus, die Liste bleibt stehen. */
const MINDEST_ZEICHEN = 2

/**
 * Lieferanten-Liste der Handy-App: ohne Suchbegriff die ersten Lieferanten
 * (offline aus dem Zwischenspeicher), mit Suchbegriff entprellt die Treffer
 * vom Server. Späte Antworten einer alten Suche werden verworfen.
 */
export function useLieferantenSuche() {
    const toast = useToast()
    const [lieferanten, setLieferanten] = useState<Lieferant[]>([])
    const [laedt, setLaedt] = useState(true)
    const [suche, setSuche] = useState('')

    useEffect(() => {
        let aktuell = true
        const laden = (anfrage: () => Promise<unknown>) => {
            setLaedt(true)
            anfrage()
                .then(daten => { if (aktuell) setLieferanten(zuLieferanten(daten)) })
                .catch(() => { if (aktuell) toast.error('Lieferanten konnten nicht geladen werden.') })
                .finally(() => { if (aktuell) setLaedt(false) })
        }

        if (!suche) {
            const id = window.setTimeout(() => laden(() => OfflineService.getLieferanten()), 0)
            return () => { aktuell = false; window.clearTimeout(id) }
        }
        if (suche.length < MINDEST_ZEICHEN) return () => { aktuell = false }
        const id = window.setTimeout(() => laden(() => OfflineService.searchLieferanten(suche)), SUCHE_NACH_MS)
        return () => { aktuell = false; window.clearTimeout(id) }
    }, [suche, toast])

    return { lieferanten, laedt, suche, setSuche }
}
