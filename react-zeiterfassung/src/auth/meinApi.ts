/**
 * Adressen für die eigenen Daten des angemeldeten Mitarbeiters. Der Anmelde-Code steht
 * nie in der Adresse (sonst landet er in Proxy-Logs), sondern nur im Header `X-Auth-Token`;
 * den setzt `createMobileFetch` in `mobileTransport.ts`.
 */
const MEIN_API = '/api/zeiterfassung/mein'

export type MeinBereich =
  | 'profil'
  | 'arbeitsgaenge'
  | 'aktiv'
  | 'heute'
  | 'saldo'
  | 'buchungen'
  | 'urlaubsverfall'
  | 'buchungszeitfenster'
  | 'langzeitkrankmeldung'

type Parameter = Record<string, string | number | boolean | null | undefined>

export function meinAdresse(bereich: MeinBereich, parameter: Parameter = {}): string {
  const abfrage = new URLSearchParams()
  for (const [name, wert] of Object.entries(parameter)) {
    if (wert !== null && wert !== undefined) abfrage.set(name, String(wert))
  }
  const text = abfrage.toString()
  return `${MEIN_API}/${bereich}${text ? `?${text}` : ''}`
}
