import type { Bild } from '../vorgaenge/bild'
import { anfragenAdresse, zuAnfrage, zuAnfrageListe, zuBild, type Anfrage, type AnfrageApiDto } from './anfrage'

/** Offene Anfragen; mit Suchbegriff die Treffer vom Server. */
export async function ladeAnfragen(suche: string): Promise<Anfrage[]> {
    const res = await fetch(anfragenAdresse(suche))
    if (!res.ok) throw new Error(`Anfragen: ${res.status}`)
    return zuAnfrageListe(await res.json())
}

/**
 * Eine einzelne Anfrage – für Links (z. B. verknüpfte Anfrage im Kalender), wenn
 * sie nicht in der Liste der offenen Anfragen steht. `null`, wenn sie nicht zu laden ist.
 */
export async function ladeAnfrage(id: number): Promise<Anfrage | null> {
    try {
        const res = await fetch(`/api/anfragen/${id}`)
        if (!res.ok) return null
        return zuAnfrage(await res.json() as AnfrageApiDto)
    } catch {
        return null
    }
}

export async function ladeAnfrageBilder(id: number): Promise<Bild[]> {
    const res = await fetch(`/api/anfragen/${id}/dokumente?gruppe=BILDER`)
    if (!res.ok) throw new Error(`Bilder: ${res.status}`)
    const daten = await res.json() as Parameters<typeof zuBild>[0][] | null
    return daten?.map(zuBild) ?? []
}

export function anfrageFotoAdresse(id: number): string {
    return `/api/anfragen/${id}/dokumente?gruppe=BILDER`
}
