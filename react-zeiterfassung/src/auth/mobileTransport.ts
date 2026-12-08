import { meinAdresse } from './meinApi'

/** Einziger Weg, auf dem der Anmelde-Code zum Server geht (nie in Adressen). */
const AUTH_HEADER = 'X-Auth-Token'

export function createMobileFetch(
  send: typeof fetch,
  getToken: () => string | null,
  origin: string,
): typeof fetch {
  return (input, init) => {
    const url = new URL(input instanceof Request ? input.url : String(input), origin)
    if (url.origin !== origin || !url.pathname.startsWith('/api/')) {
      return send(input, init)
    }
    const headers = new Headers(init?.headers ?? (input instanceof Request ? input.headers : undefined))
    // Ein ausdrücklich gesetzter Code (Anmeldeprüfung eines neuen Codes) bleibt stehen.
    if (!headers.has(AUTH_HEADER)) {
      const token = getToken()
      if (!token) return send(input, init)
      headers.set(AUTH_HEADER, token)
    }
    // Der eigene Code-Header darf bei einer Weiterleitung nicht den Ursprung verlassen.
    return send(input, { ...init, headers, redirect: 'error' })
  }
}

export class TokenLoginError extends Error {
  readonly retryAfterSeconds: number
  constructor(message: string, retryAfterSeconds = 0) {
    super(message)
    this.retryAfterSeconds = retryAfterSeconds
  }
}

export interface TokenEmployee {
  id: number
  vorname: string
  nachname: string
  aktiv: boolean
}

export function tokenRetryError(response: Response): TokenLoginError {
  const rawSeconds = Number(response.headers.get('Retry-After'))
  const seconds = Number.isFinite(rawSeconds) && rawSeconds > 0 ? Math.ceil(rawSeconds) : 2
  return new TokenLoginError('Zu viele Anmeldeversuche. Bitte warte kurz.', seconds)
}

export async function validateLoginToken(token: string, send: typeof fetch = fetch): Promise<TokenEmployee> {
  // Der zu prüfende Code ist beim ersten Anmelden noch nicht gespeichert: ausdrücklich mitgeben.
  const response = await send(meinAdresse('profil'), {
    cache: 'no-store',
    headers: { [AUTH_HEADER]: token },
    redirect: 'error',
  })
  if (response.status === 429) {
    throw tokenRetryError(response)
  }
  if ([401, 403, 404].includes(response.status)) {
    throw new TokenLoginError('Code ungültig. Bitte prüfe die Eingabe oder hol dir im Büro einen neuen QR-Code.')
  }
  if (!response.ok) throw new TokenLoginError('Server nicht erreichbar. Bitte später erneut versuchen.')
  const employee: TokenEmployee = await response.json()
  if (!employee.id || employee.aktiv === false) throw new TokenLoginError('Code ungültig. Bitte im Büro einen neuen QR-Code holen.')
  return employee
}

export const LOGIN_RETRY_KEY = 'zeiterfassung_login_retry_until'
export function readLoginRetryAt(): number {
  const value = Number(sessionStorage.getItem(LOGIN_RETRY_KEY))
  return Number.isFinite(value) && value > Date.now() ? value : 0
}
