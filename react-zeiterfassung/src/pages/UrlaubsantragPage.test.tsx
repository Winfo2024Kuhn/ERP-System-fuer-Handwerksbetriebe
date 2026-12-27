import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { ToastProvider } from '../components/ui/toast'
import { ConfirmProvider } from '../components/ui/confirm-dialog'
import UrlaubsantragPage from './UrlaubsantragPage'
beforeEach(() => vi.stubGlobal('fetch', vi.fn(async url => new Response(JSON.stringify(String(url).includes('resturlaub') ? { verbleibend: 20 } : []), { status: 200 }))))
afterEach(() => vi.unstubAllGlobals())
it('wählt eigene Kalenderdaten und verhindert ein Ende vor dem Beginn', async () => {
 const user = userEvent.setup()
 render(<MemoryRouter><ToastProvider><ConfirmProvider><UrlaubsantragPage mitarbeiter={{ id: 1, name: 'Max Mustermann' }} /></ConfirmProvider></ToastProvider></MemoryRouter>)
 await user.click(screen.getByRole('button', { name: 'Vom (Erster Tag)' }))
 const today = new Date()
 const label = new Date(today.getFullYear(), today.getMonth(), 15).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
 await user.click(screen.getByRole('button', { name: label }))
 expect(screen.getByRole('button', { name: 'Vom (Erster Tag)' })).toHaveTextContent(label)
 await user.click(screen.getByRole('button', { name: 'Bis (Letzter Tag)' }))
 const previous = new Date(today.getFullYear(), today.getMonth(), 14).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
 expect(screen.getByRole('button', { name: previous })).toBeDisabled()
})
it('meldet nicht erreichbare Abwesenheitsdaten', async () => {
 vi.mocked(fetch).mockResolvedValue(new Response('{}', { status: 500 }))
 render(<MemoryRouter><ToastProvider><ConfirmProvider><UrlaubsantragPage mitarbeiter={{ id: 1, name: 'Max Mustermann' }} /></ConfirmProvider></ToastProvider></MemoryRouter>)
 expect((await screen.findAllByRole('alert'))[0]).toHaveTextContent(/geladen|laden/)
})

it('kann Zeitausgleich mit aktuellem Zeitkonto-Saldo auswählen und beantragen', async () => {
    localStorage.setItem('zeiterfassung_token', 'test-token')
    const user = userEvent.setup()
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input)
        if (url.includes('/api/zeiterfassung/mein/saldo')) {
            return new Response(JSON.stringify({
                gesamt: { saldo: 14.5 }
            }), { status: 200 })
        }
        if (url.includes('/api/zeitverwaltung/feiertage/zwischen')) {
            return new Response(JSON.stringify([]), { status: 200 })
        }
        if (url.includes('/api/urlaub/antraege') && init?.method === 'POST') {
            return new Response(JSON.stringify({ id: 99, typ: 'ZEITAUSGLEICH' }), { status: 200 })
        }
        return new Response(JSON.stringify([]), { status: 200 })
    })

    render(
        <MemoryRouter initialEntries={['/urlaub?typ=ZEITAUSGLEICH']}>
            <ToastProvider>
                <ConfirmProvider>
                    <UrlaubsantragPage mitarbeiter={{ id: 1, name: 'Max Mustermann' }} />
                </ConfirmProvider>
            </ToastProvider>
        </MemoryRouter>
    )

    await waitFor(() => expect(screen.getByText(/Aktuelles Zeitkonto:\s*\+14,5\s*Std\./)).toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'Zeitausgleich beantragen' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Vom (Erster Tag)' }))
    const today = new Date()
    const label = new Date(today.getFullYear(), today.getMonth(), 15).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
    await user.click(screen.getByRole('button', { name: label }))
    await user.click(screen.getByRole('button', { name: 'Bis (Letzter Tag)' }))
    await user.click(screen.getByRole('button', { name: label }))

    await user.click(screen.getByRole('button', { name: 'Zeitausgleich beantragen' }))

    await waitFor(() => {
        expect(fetch).toHaveBeenCalledWith('/api/urlaub/antraege', expect.objectContaining({
            method: 'POST',
            body: expect.stringContaining('"typ":"ZEITAUSGLEICH"')
        }))
    })

    expect(await screen.findByText('Dein Zeitausgleichsantrag wurde erfolgreich übermittelt.')).toBeInTheDocument()
})


vi.mock('../services/audioRecorderService', async () => {
    const echt = await vi.importActual<typeof import('../services/audioRecorderService')>('../services/audioRecorderService')
    return { ...echt, mikrofonWirdUnterstuetzt: () => true }
})

it('bietet am Bemerkungsfeld einen Diktier-Knopf an', async () => {
    render(<MemoryRouter><ToastProvider><ConfirmProvider><UrlaubsantragPage mitarbeiter={{ id: 1, name: 'Max Mustermann' }} /></ConfirmProvider></ToastProvider></MemoryRouter>)

    // Der feldName landet im aria-label — so ist belegt, dass die Seite ihn
    // durchreicht und nicht den Standardwert "Text" stehen laesst.
    expect(await screen.findByRole('button', { name: 'Bemerkung diktieren' })).toBeInTheDocument()
})

function mockUebersicht() {
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
        const url = String(input)
        if (url.startsWith('/api/mein-urlaub/antraege')) return new Response(JSON.stringify({ eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 20 }), { status: 200 })
        if (url.includes('resturlaub')) return new Response(JSON.stringify({ verbleibend: 12.5, jahr: 2026 }), { status: 200 })
        return new Response(JSON.stringify([]), { status: 200 })
    })
}

function renderUrlaubsantrag() {
    return render(<MemoryRouter><ToastProvider><ConfirmProvider><UrlaubsantragPage mitarbeiter={{ id: 1, name: 'Max Mustermann' }} /></ConfirmProvider></ToastProvider></MemoryRouter>)
}

it('zeigt halbe Resturlaubstage mit Komma', async () => {
    mockUebersicht()
    renderUrlaubsantrag()
    expect(await screen.findByText('12,5 Urlaubstage übrig')).toBeInTheDocument()
    expect(screen.queryByText(/aus dem Vorjahr/)).toBeNull()
})

it('zeigt den Rest aus dem Vorjahr mit Verfallsdatum getrennt an', async () => {
    mockUebersicht()
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
        const url = String(input)
        if (url.includes('resturlaub')) {
            return new Response(JSON.stringify({ verbleibend: 33.5, jahr: 2026, ausVorjahrOffen: 3.5, verfallen: 0, verfallsdatum: '2026-03-31' }), { status: 200 })
        }
        return new Response(JSON.stringify([]), { status: 200 })
    })
    renderUrlaubsantrag()
    expect(await screen.findByText('33,5 Urlaubstage übrig')).toBeInTheDocument()
    expect(screen.getByText('davon 3,5 Tage aus dem Vorjahr – bis 31.03.2026 nehmen, danach verfallen sie')).toBeInTheDocument()
})

it('öffnet mit ?ansicht=uebersicht direkt „Meine Anträge“ (Sprung aus der Nachrichten-Glocke)', async () => {
    mockUebersicht()
    render(<MemoryRouter initialEntries={['/urlaub?ansicht=uebersicht']}><ToastProvider><ConfirmProvider><UrlaubsantragPage mitarbeiter={{ id: 1, name: 'Max Mustermann' }} /></ConfirmProvider></ToastProvider></MemoryRouter>)
    expect(await screen.findByText('Du hast noch keinen Antrag gestellt.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Meine Anträge' })).toBeInTheDocument()
})

it('sagt bei „Krankheit“, was bei Krankheit im Urlaub zu tun ist, und sperrt nichts', async () => {
    renderUrlaubsantrag()
    const hinweis = 'Bist du im Urlaub krank? Gib dein Attest im Büro ab, dann bekommst du die Urlaubstage zurück.'
    expect(screen.queryByText(hinweis)).not.toBeInTheDocument()
    await userEvent.click(await screen.findByRole('button', { name: /Krankheit/ }))
    expect(screen.getByText(hinweis)).toBeInTheDocument()
})
