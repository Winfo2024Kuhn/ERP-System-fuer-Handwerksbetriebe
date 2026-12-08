import { meinAdresse } from './meinApi'
import { tokenRetryError } from './mobileTransport'

/**
 * Ergebnis des Abgleichs der gespeicherten Anmeldung mit dem Server:
 * - `ok`: Code gilt, Mitarbeiter aktiv.
 * - `abgemeldet`: Code im Büro ersetzt oder Mitarbeiter deaktiviert (nur 401 des Filters, `aktiv: false`).
 * - `warten`: zu viele Anfragen aus diesem Netz (429); sagt nichts über den Code.
 * - `unbekannt`: kein Netz, Serverfehler, 403 (Code gilt, Anfrage nicht erlaubt) oder 404
 *   (Zwischenstation ohne die Route); angemeldet bleiben, sonst meldet ein altes Gateway alle Handys ab.
 */
export type Anmeldestand =
  | { art: 'ok' }
  | { art: 'abgemeldet' }
  | { art: 'warten'; sekunden: number }
  | { art: 'unbekannt' }

/** Den Code setzt `createMobileFetch` als Header; hier steht er nie in der Adresse. */
export async function pruefeAnmeldung(send: typeof fetch = fetch): Promise<Anmeldestand> {
  try {
    const res = await send(meinAdresse('profil'), { cache: 'no-store' })
    if (res.status === 429) return { art: 'warten', sekunden: tokenRetryError(res).retryAfterSeconds }
    if (res.status === 401) return { art: 'abgemeldet' }
    if (!res.ok) return { art: 'unbekannt' }
    const profil = await res.json() as { aktiv?: boolean }
    return profil.aktiv === false ? { art: 'abgemeldet' } : { art: 'ok' }
  } catch {
    return { art: 'unbekannt' }
  }
}

// Übersteht einen Neustart der App, damit der Hinweis auf der Einrichtungsseite stehen bleibt.
const ABGEMELDET_KEY = 'zeiterfassung_abgemeldet'

export const merkeAbmeldung = () => localStorage.setItem(ABGEMELDET_KEY, '1')
export const abmeldungGemerkt = () => localStorage.getItem(ABGEMELDET_KEY) === '1'
export const vergissAbmeldung = () => localStorage.removeItem(ABGEMELDET_KEY)
