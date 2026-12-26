import type { AntragStatus, AntragTyp } from '../../lib/urlaubsantrag'

/** Eigene Anträge, dieselben Endpunkte wie am PC. Wer man ist, liest der Server aus der Anmeldung. */
const BASIS = '/api/mein-urlaub/antraege'
const SEITENGROESSE = 20

export type AntragFilter = AntragStatus | 'ALLE'

export interface MeinAntrag {
    id: number
    typ: AntragTyp
    von: string
    bis: string
    status: AntragStatus
    bemerkung: string | null
    /** Sofort, nur mit Zustimmung eines Admins, schon beantragt oder (null) gar nicht. */
    rueckzug: 'SOFORT' | 'MIT_GENEHMIGUNG' | 'BEANTRAGT' | null
}

export interface AntragSeite {
    eintraege: MeinAntrag[]
    gesamt: number
}

export async function ladeMeineAntraege(filter: AntragFilter, seite: number): Promise<AntragSeite> {
    const parameter = new URLSearchParams(filter === 'ALLE' ? {} : { status: filter })
    parameter.set('seite', String(seite))
    parameter.set('groesse', String(SEITENGROESSE))
    const res = await fetch(`${BASIS}?${parameter}`)
    if (!res.ok) throw new Error(`Antwort ${res.status}`)
    return await res.json() as AntragSeite
}

export const zieheZurueck = (id: number) => fetch(`${BASIS}/${encodeURIComponent(id)}/zurueckziehen`, { method: 'POST' })
