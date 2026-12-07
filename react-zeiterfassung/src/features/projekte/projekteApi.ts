import { OfflineService } from '../../services/OfflineService'
import type { Bild } from '../vorgaenge/bild'
import type { Projekt } from './projekt'

/**
 * Offene Projekte: ohne Suchbegriff alle aus dem Zwischenspeicher (auch ohne Netz),
 * mit Suchbegriff die Treffer vom Server. Abgeschlossene Projekte fallen weg.
 */
export async function ladeProjekte(suche: string): Promise<Projekt[]> {
    const daten = (suche ? await OfflineService.searchProjekte(suche) : await OfflineService.getProjekte()) as Projekt[]
    return daten.filter(p => !p.abgeschlossen)
}

/**
 * Ein einzelnes Projekt – für Links (z. B. verknüpfter Auftrag im Kalender), wenn
 * es nicht in der Liste der offenen Projekte steht. `null`, wenn es nicht zu laden ist.
 */
export async function ladeProjekt(id: number): Promise<Projekt | null> {
    try {
        const res = await fetch(`/api/zeiterfassung/projekte/${id}`)
        if (!res.ok) return null
        return await res.json() as Projekt
    } catch {
        return null
    }
}

export async function ladeProjektBilder(id: number): Promise<Bild[]> {
    const res = await fetch(`/api/zeiterfassung/projekte/${id}/bilder`)
    if (!res.ok) throw new Error(`Bilder: ${res.status}`)
    return (await res.json() as Bild[] | null) ?? []
}

export function projektFotoAdresse(id: number): string {
    return `/api/projekte/${id}/dokumente?gruppe=BILDER`
}
