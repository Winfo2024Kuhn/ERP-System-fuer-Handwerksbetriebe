import type { LieferantAnsprechpartnerKurz } from './ansprechpartner'

/** Lieferant, wie die Handy-App ihn anzeigt (`/api/zeiterfassung/lieferanten`). */
export interface Lieferant {
    id: number
    lieferantenname: string
    /** Zweiter Name, unter dem die Firma im Betrieb bekannt ist */
    aliasName?: string
    ort?: string
    strasse?: string
    plz?: string
    telefon?: string
    mobiltelefon?: string
    /** Leer, wenn der Lieferant keine hat (oder ein alter Offline-Stand ohne das Feld). */
    ansprechpartner?: LieferantAnsprechpartnerKurz[]
    eigeneKundennummer?: string
    lieferantenTyp?: string
    kundenEmails?: string[]
}

/** Der Server schickt den Namen als `firmenname`, ältere Offline-Stände als `lieferantenname`. */
export type LieferantRoh = Omit<Lieferant, 'lieferantenname'> & { lieferantenname?: string; firmenname?: string }

export function zuLieferanten(roh: unknown): Lieferant[] {
    return (roh as LieferantRoh[]).map(l => ({ ...l, lieferantenname: l.lieferantenname || l.firmenname || '' }))
}
