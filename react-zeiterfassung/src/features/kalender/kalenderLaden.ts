import type { Feiertag, Geburtstag, KalenderEintrag, KalenderTermin, TeamAbwesenheit } from './typen'
import { monatsGrenzen, terminAusAbwesenheit, terminAusEintrag, terminAusFeiertag, terminAusGeburtstag } from './kalenderDaten'

/** Anfragen für den Handy-Kalender. Der Anmelde-Code reist im Header (createMobileFetch), nie in der Adresse. */

async function ladeJson(url: string): Promise<unknown> {
    const res = await fetch(url)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    return res.json()
}

const alsListe = <T,>(wert: unknown): T[] => (Array.isArray(wert) ? (wert as T[]) : [])

/** `YYYY-MM` → { jahr, monat } (1-basiert). */
function monatAusKey(key: string): { jahr: number; monat: number } {
    const [jahr, monat] = key.split('-').map(Number)
    return { jahr, monat }
}

export interface MonatsErgebnis {
    termine: KalenderTermin[]
    /** Die Geburtstage fehlen (Nebenliste); Termine und Abwesenheiten sind trotzdem da. */
    ohneGeburtstage: boolean
}

/**
 * Termine und Team-Abwesenheiten eines Monats (`YYYY-MM`); ein Fehler dort bricht den Monat ab.
 * Geburtstage sind eine Nebenliste: schlägt nur sie fehl, bleibt der Monat nutzbar.
 */
export async function ladeMonatsTermine(key: string): Promise<MonatsErgebnis> {
    const m = monatAusKey(key)
    const grenzen = monatsGrenzen(m)
    const zeitraum = `von=${encodeURIComponent(grenzen.von)}&bis=${encodeURIComponent(grenzen.bis)}`
    const geburtstageAnfrage = ladeJson(`/api/kalender/mobile/geburtstage?${zeitraum}`)
        .then(liste => alsListe<Geburtstag>(liste).map(terminAusGeburtstag))
        .catch((err: unknown) => {
            // Nur das Fehlerobjekt („HTTP 500“), keine URL.
            console.error('Geburtstage konnten nicht geladen werden:', err)
            return null
        })
    const [eintraege, abwesenheiten, geburtstage] = await Promise.all([
        ladeJson(`/api/kalender/mobile?jahr=${encodeURIComponent(m.jahr)}&monat=${encodeURIComponent(m.monat)}`),
        ladeJson(`/api/abwesenheit/team?${zeitraum}`),
        geburtstageAnfrage,
    ])
    return {
        termine: [
            ...alsListe<KalenderEintrag>(eintraege).map(terminAusEintrag),
            ...alsListe<TeamAbwesenheit>(abwesenheiten).map(terminAusAbwesenheit),
            ...(geburtstage ?? []),
        ],
        ohneGeburtstage: geburtstage === null,
    }
}

/** Feiertage eines Jahres. */
export async function ladeFeiertage(jahr: number): Promise<KalenderTermin[]> {
    const feiertage = await ladeJson(`/api/zeiterfassung/feiertage?jahr=${encodeURIComponent(jahr)}`)
    return alsListe<Feiertag>(feiertage).map(terminAusFeiertag)
}
