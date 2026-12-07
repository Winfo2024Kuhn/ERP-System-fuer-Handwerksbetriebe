import type { Bild } from '../vorgaenge/bild'

/** Eine Anfrage, wie die Handy-App sie anzeigt. */
export interface Anfrage {
    id: number
    bauvorhaben: string
    kundenName: string
    kundenOrt?: string
    kundenStrasse?: string
    kundenPlz?: string
    kundenTelefon?: string
    kundenMobil?: string
    ansprechpartner?: string
    kundennummer?: string
    projektStrasse?: string
    projektPlz?: string
    projektOrt?: string
    abgeschlossen?: boolean
}

/** Rohform einer Anfrage, wie sie /api/anfragen (Liste und Einzelabruf) liefert. */
export interface AnfrageApiDto {
    id: number
    bauvorhaben: string
    kundenName?: string
    kundenOrt?: string
    kundenStrasse?: string
    kundenPlz?: string
    kundenTelefon?: string
    kundenMobiltelefon?: string
    kundennummer?: string
    kundenAnsprechpartner?: string
    projektStrasse?: string
    projektPlz?: string
    projektOrt?: string
    abgeschlossen?: boolean
}

/** Dokument der Gruppe BILDER an einer Anfrage. */
interface AnfrageDokumentDto {
    id: number
    originalDateiname: string
    url: string
    thumbnailUrl?: string
}

export function zuAnfrage(a: AnfrageApiDto): Anfrage {
    return {
        id: a.id,
        bauvorhaben: a.bauvorhaben,
        kundenName: a.kundenName || 'Kein Kunde',
        kundenOrt: a.kundenOrt,
        kundenStrasse: a.kundenStrasse,
        kundenPlz: a.kundenPlz,
        kundenTelefon: a.kundenTelefon,
        kundenMobil: a.kundenMobiltelefon,
        kundennummer: a.kundennummer,
        ansprechpartner: a.kundenAnsprechpartner,
        projektStrasse: a.projektStrasse,
        projektPlz: a.projektPlz,
        projektOrt: a.projektOrt,
        abgeschlossen: a.abgeschlossen,
    }
}

/** Antwort der Liste (nackte Liste oder Seite) → nur nicht beendete Anfragen. */
export function zuAnfrageListe(daten: unknown): Anfrage[] {
    const seite = daten as { content?: AnfrageApiDto[]; anfragen?: AnfrageApiDto[] }
    const liste: AnfrageApiDto[] = Array.isArray(daten) ? daten : (seite.content || seite.anfragen || [])
    return liste.filter(a => !a.abgeschlossen).map(zuAnfrage)
}

export function zuBild(d: AnfrageDokumentDto): Bild {
    return {
        id: d.id,
        name: d.originalDateiname,
        url: d.url,
        thumbnailUrl: d.thumbnailUrl || (d.url ? d.url + '/thumbnail' : undefined),
    }
}

/** Ohne Suche die ersten 15 Anfragen, mit Suche bis zu 20 Treffer (Freitext über Bauvorhaben, Kunde, Ansprechpartner …). */
export function anfragenAdresse(suche: string): string {
    return suche ? `/api/anfragen?q=${encodeURIComponent(suche)}&size=20` : '/api/anfragen?size=15'
}
