import { describe, it, expect, vi } from 'vitest'
import { createMobileFetch, validateLoginToken, TokenLoginError } from './mobileTransport'

describe('mobiler Transport', () => {
  it('sendet Codes ausschließlich an die eigene API und bewahrt bestehende Request-Header', async () => {
    const send = vi.fn().mockResolvedValue(new Response('{}'))
    const fetch = createMobileFetch(send, () => 'test-token', 'https://erp.example')
    await fetch('/api/zeiterfassung/start', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}' })
    expect(new Headers(send.mock.calls[0][1].headers).get('X-Auth-Token')).toBe('test-token')
    expect(new Headers(send.mock.calls[0][1].headers).get('Content-Type')).toBe('application/json')
    await fetch(new Request('https://erp.example/api/projekte', { headers: { 'X-Test': 'erhalten' } }))
    expect(new Headers(send.mock.calls[1][1].headers).get('X-Test')).toBe('erhalten')
    await fetch('https://other.example/api/projekte')
    expect(send.mock.calls[2][1]).toBeUndefined()
    await fetch('/assets/logo.png')
    expect(send.mock.calls[3][1]).toBeUndefined()
  })
  it('hängt den Code auch an die Anmeldeprüfung, überschreibt aber einen ausdrücklich gesetzten Code nicht', async () => {
    const send = vi.fn().mockResolvedValue(new Response('{}'))
    const fetch = createMobileFetch(send, () => 'old-token', 'https://erp.example')
    await fetch('/api/zeiterfassung/mein/profil')
    expect(new Headers(send.mock.calls[0][1]?.headers).get('X-Auth-Token')).toBe('old-token')
    await fetch('/api/zeiterfassung/mein/profil', { headers: { 'X-Auth-Token': 'new-token' } })
    expect(new Headers(send.mock.calls[1][1]?.headers).get('X-Auth-Token')).toBe('new-token')
    expect(new Request('https://erp.example/', send.mock.calls[1][1]).redirect).toBe('error')
  })
  it('verhindert automatische Weiterleitungen von Requests mit dem persönlichen Code', async () => {
    const send = vi.fn().mockResolvedValue(new Response('{}'))
    await createMobileFetch(send, () => 'test-token', 'https://erp.example')('/api/projekte')
    const request = new Request('https://erp.example/api/projekte', send.mock.calls[0][1])
    expect(request.redirect).toBe('error')
  })
  it('prüft einen neuen Code über den Header, nie über die Adresse', async () => {
    const send = vi.fn().mockResolvedValue(new Response(JSON.stringify({ id: 7, vorname: 'Max', nachname: 'Mustermann', aktiv: true })))
    await expect(validateLoginToken('neuer-code', send)).resolves.toMatchObject({ id: 7 })
    const [url, init] = send.mock.calls[0]
    expect(url).toBe('/api/zeiterfassung/mein/profil')
    expect(String(url)).not.toContain('neuer-code')
    expect(new Headers(init.headers).get('X-Auth-Token')).toBe('neuer-code')
    expect(init.redirect).toBe('error')
    expect(init.cache).toBe('no-store')
  })
  it('übernimmt die serverseitige Wartezeit und unterscheidet ungültige Codes von Serverausfall', async () => {
    const send = vi.fn().mockResolvedValue(new Response('{}', { status: 429, headers: { 'Retry-After': '4' } }))
    await expect(validateLoginToken('ungueltig', send)).rejects.toMatchObject({ retryAfterSeconds: 4 })
    send.mockResolvedValue(new Response('{}', { status: 401 }))
    await expect(validateLoginToken('ungueltig', send)).rejects.toBeInstanceOf(TokenLoginError)
    send.mockImplementation(async () => new Response('{}', { status: 401 }))
    await expect(validateLoginToken('ungueltig', send)).rejects.toThrow('Code ungültig')
    send.mockImplementation(async () => new Response('{}', { status: 503 }))
    await expect(validateLoginToken('test', send)).rejects.toThrow('Server')
  })
})
