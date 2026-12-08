import { afterEach, describe, expect, it, vi } from 'vitest'
import { abmeldungGemerkt, merkeAbmeldung, pruefeAnmeldung, vergissAbmeldung } from './anmeldungPruefen'

const antwort = (status: number, body: unknown = {}, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(body), { status, headers })

afterEach(() => { localStorage.clear() })

describe('pruefeAnmeldung', () => {
  it('fragt das eigene Profil ohne Code in der Adresse ab', async () => {
    const send = vi.fn().mockResolvedValue(antwort(200, { id: 1, aktiv: true }))
    await expect(pruefeAnmeldung(send)).resolves.toEqual({ art: 'ok' })
    expect(send).toHaveBeenCalledWith('/api/zeiterfassung/mein/profil', { cache: 'no-store' })
  })

  it('meldet nur bei HTTP 401 ab (Code ersetzt, ungültig oder Mitarbeiter deaktiviert)', async () => {
    await expect(pruefeAnmeldung(vi.fn().mockResolvedValue(antwort(401)))).resolves.toEqual({ art: 'abgemeldet' })
  })

  // 403 heißt beim Filter „Code gilt, aber diese Anfrage nicht“; 404 kommt von einer Zwischenstation
  // (z. B. Gateway ohne die neue Route). Beides sagt nichts über den Code, also angemeldet bleiben.
  it.each([403, 404, 500, 502])('bleibt bei HTTP %s angemeldet', async status => {
    await expect(pruefeAnmeldung(vi.fn().mockResolvedValue(antwort(status)))).resolves.toEqual({ art: 'unbekannt' })
  })

  it('meldet ab, wenn der Mitarbeiter nicht mehr aktiv ist', async () => {
    await expect(pruefeAnmeldung(vi.fn().mockResolvedValue(antwort(200, { id: 1, aktiv: false })))).resolves.toEqual({ art: 'abgemeldet' })
  })

  it('bleibt bei zu vielen Anfragen angemeldet und nennt die Wartezeit', async () => {
    await expect(pruefeAnmeldung(vi.fn().mockResolvedValue(antwort(429, {}, { 'Retry-After': '7' }))))
      .resolves.toEqual({ art: 'warten', sekunden: 7 })
  })

  it('bleibt bei Netz- und Serverfehlern angemeldet', async () => {
    await expect(pruefeAnmeldung(vi.fn().mockRejectedValue(new TypeError('offline')))).resolves.toEqual({ art: 'unbekannt' })
    await expect(pruefeAnmeldung(vi.fn().mockResolvedValue(antwort(503)))).resolves.toEqual({ art: 'unbekannt' })
    await expect(pruefeAnmeldung(vi.fn().mockResolvedValue(new Response('kein json')))).resolves.toEqual({ art: 'unbekannt' })
  })
})

describe('Abmeldung merken', () => {
  it('merkt sich die Abmeldung über einen Neustart und vergisst sie nach der nächsten Anmeldung', () => {
    expect(abmeldungGemerkt()).toBe(false)
    merkeAbmeldung()
    expect(abmeldungGemerkt()).toBe(true)
    vergissAbmeldung()
    expect(abmeldungGemerkt()).toBe(false)
  })
})
