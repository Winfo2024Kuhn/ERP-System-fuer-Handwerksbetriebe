import { act, cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { OfflineService, type SyncResult } from './services/OfflineService'
import { ToastProvider } from './components/ui/toast'

vi.mock('./pages/DashboardPage', () => ({ default: () => <div data-testid="dashboard" /> }))
vi.mock('html5-qrcode', () => ({ Html5Qrcode: vi.fn() }))
vi.mock('./services/notificationBootstrap', () => ({
  starteBenachrichtigungenFallsErlaubt: vi.fn(),
  stoppeBenachrichtigungsIntervall: vi.fn(),
}))
vi.mock('./services/NotificationService', () => ({
  NotificationService: { loadAndCheck: vi.fn(), confirmValidatedTokenForSW: vi.fn() },
}))
vi.mock('./services/OfflineService', async () => {
  const actual = await vi.importActual<typeof import('./services/OfflineService')>('./services/OfflineService')
  return {
    ...actual,
    speicherDauerhaftAnfordern: vi.fn(async () => true),
    OfflineService: { syncAll: vi.fn(), getPendingCount: vi.fn(), alteCodeSchluesselEntfernen: vi.fn() },
  }
})

const CODE = '00000000-0000-4000-8000-00000000c0de'
const HINWEIS = 'Dieses Handy ist abgemeldet. Bitte im Büro einen neuen QR-Code holen und scannen.'
const erfolg: SyncResult = { success: true, pendingSynced: 0, pendingFailed: 0, pendingDiscarded: 0, allPendingCleared: true, startSynced: false }

const fetchMock = vi.fn<typeof fetch>()

async function starteApp() {
  render(<ToastProvider><MemoryRouter><App /></MemoryRouter></ToastProvider>)
  await act(async () => { await new Promise(r => setTimeout(r, 0)) })
}

function angemeldet() {
  localStorage.setItem('zeiterfassung_token', CODE)
  localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann' }))
}

describe('App – Anmeldung mit dem Code', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
    vi.mocked(OfflineService.syncAll).mockResolvedValue(erfolg)
    vi.mocked(OfflineService.getPendingCount).mockResolvedValue(0)
    vi.mocked(OfflineService.alteCodeSchluesselEntfernen).mockResolvedValue(undefined)
  })

  afterEach(() => {
    cleanup()
    vi.unstubAllGlobals()
    vi.clearAllMocks()
    fetchMock.mockReset()
    localStorage.clear()
    window.history.replaceState(null, '', '/')
  })

  it('meldet ein Handy mit ersetztem Code ab und sagt das auf der Einrichtungsseite, auch nach Neustart', async () => {
    angemeldet()
    fetchMock.mockResolvedValue(new Response('{}', { status: 401 }))
    await starteApp()

    expect(await screen.findByText(HINWEIS)).toBeVisible()
    expect(localStorage.getItem('zeiterfassung_token')).toBeNull()
    expect(fetchMock).toHaveBeenCalledWith('/api/zeiterfassung/mein/profil', expect.anything())
    expect(fetchMock.mock.calls.every(([url]) => !String(url).includes(CODE))).toBe(true)

    cleanup()
    await starteApp()
    expect(await screen.findByText(HINWEIS)).toBeVisible()
  })

  it('bleibt bei zu vielen Anfragen und bei Netzfehlern angemeldet', async () => {
    angemeldet()
    fetchMock.mockResolvedValue(new Response('{}', { status: 429, headers: { 'Retry-After': '30' } }))
    await starteApp()
    expect(screen.getByTestId('dashboard')).toBeInTheDocument()
    expect(localStorage.getItem('zeiterfassung_token')).toBe(CODE)
    cleanup()

    fetchMock.mockRejectedValue(new TypeError('offline'))
    await starteApp()
    expect(screen.getByTestId('dashboard')).toBeInTheDocument()
    expect(screen.queryByText(HINWEIS)).not.toBeInTheDocument()
  })

  it('meldet sich über einen Link mit #token= an, prüft den Code per Header und nimmt ihn aus der Adresse', async () => {
    window.history.replaceState(null, '', `/zeiterfassung/#token=${CODE}`)
    localStorage.setItem('zeiterfassung_abgemeldet', '1')
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true })))
    await starteApp()

    expect(await screen.findByTestId('dashboard')).toBeInTheDocument()
    expect(window.location.href).not.toContain(CODE)
    expect(window.location.hash).toBe('')
    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('/api/zeiterfassung/mein/profil')
    expect(new Headers(init?.headers).get('X-Auth-Token')).toBe(CODE)
    expect(localStorage.getItem('zeiterfassung_token')).toBe(CODE)
    expect(localStorage.getItem('zeiterfassung_abgemeldet')).toBeNull()
  })

  it('räumt beim Start gemerkte Daten mit dem Code im Schlüssel weg, auch wenn das fehlschlägt', async () => {
    angemeldet()
    vi.mocked(OfflineService.alteCodeSchluesselEntfernen).mockRejectedValue(new Error('IndexedDB gesperrt'))
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ id: 1, aktiv: true })))
    await starteApp()

    expect(OfflineService.alteCodeSchluesselEntfernen).toHaveBeenCalledTimes(1)
    expect(screen.getByTestId('dashboard')).toBeInTheDocument()
  })

  it('liest alte QR-Codes mit ?token= weiter', async () => {
    window.history.replaceState(null, '', `/zeiterfassung/?token=${CODE}`)
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true })))
    await starteApp()

    expect(await screen.findByTestId('dashboard')).toBeInTheDocument()
    expect(window.location.search).toBe('')
    expect(new Headers(fetchMock.mock.calls[0][1]?.headers).get('X-Auth-Token')).toBe(CODE)
  })
})
