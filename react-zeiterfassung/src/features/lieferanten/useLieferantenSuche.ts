import { useSuchListe } from '../../hooks/useSuchListe'
import { OfflineService } from '../../services/OfflineService'
import { zuLieferanten, type Lieferant } from './lieferant'

/** Ohne Suchbegriff die ersten Lieferanten (offline aus dem Zwischenspeicher), sonst die Treffer vom Server. */
async function ladeLieferanten(suche: string): Promise<Lieferant[]> {
    return zuLieferanten(suche ? await OfflineService.searchLieferanten(suche) : await OfflineService.getLieferanten())
}

/**
 * Lieferanten-Liste der Handy-App: lädt und sucht entprellt über `useSuchListe`
 * (späte Antworten verworfen, Fehler als Toast).
 */
export function useLieferantenSuche() {
    const { eintraege, laedt, suche, setSuche } = useSuchListe(ladeLieferanten, 'Lieferanten konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.')
    return { lieferanten: eintraege, laedt, suche, setSuche }
}
