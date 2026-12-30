import { oeffneBuchungsDB } from './buchungsWarteschlange'

/**
 * Speicher-Schlüssel für die eigenen Daten auf dem Handy (`master_data` in IndexedDB).
 * Sie hängen an der Mitarbeiter-ID, nie am Anmelde-Code: Der Code ist ein Schlüssel zur
 * App und gehört weder in Adressen noch in Speicher-Schlüssel.
 */
export type MeinCacheArt = 'heute_gearbeitet' | 'zeitkonto_status' | 'tagesbuchungen' | 'scan_rechte' | 'wareneingang_stand'

/** Mitarbeiter-ID aus der gespeicherten Anmeldung (`App.tsx` legt sie zusammen mit dem Code ab). */
export function eigeneMitarbeiterId(): number | null {
  try {
    const gespeichert: unknown = JSON.parse(localStorage.getItem('zeiterfassung_mitarbeiter') ?? 'null')
    const id = (gespeichert as { id?: unknown } | null)?.id
    return typeof id === 'number' ? id : null
  } catch {
    return null
  }
}

/** z. B. `tagesbuchungen@7@2026-12-08`; `null` ohne bekannte Mitarbeiter-ID (dann nichts merken). */
export function meinCacheSchluessel(art: MeinCacheArt, ...zusatz: string[]): string | null {
  const id = eigeneMitarbeiterId()
  return id === null ? null : [art, String(id), ...zusatz].join('@')
}

// Frühere Fassungen: `heute_gearbeitet_<Code>`, `zeitkonto_status_<Code>`, `tagesbuchungen_<Code>_<Datum>`.
const ALTER_SCHLUESSEL = /^(heute_gearbeitet|zeitkonto_status|tagesbuchungen)_/

/**
 * Entfernt beim Start einmal gemerkte Daten, deren Schlüssel noch den Code enthält.
 * Fasst nur `master_data` an; wartende Buchungen (`pending`) bleiben unberührt.
 */
export async function alteCodeSchluesselEntfernen(): Promise<void> {
  const db = await oeffneBuchungsDB()
  const schluessel = await db.getAllKeys('master_data')
  const alt = schluessel.filter(k => ALTER_SCHLUESSEL.test(String(k)))
  await Promise.all(alt.map(k => db.delete('master_data', k)))
}
