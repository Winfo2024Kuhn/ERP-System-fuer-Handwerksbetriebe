import 'fake-indexeddb/auto'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { ConfirmProvider } from '../components/ui/confirm-dialog'
import { ToastProvider } from '../components/ui/toast'
import { lieferung } from '../features/wareneingang/testdaten'
import { testServer, vieleLieferungen } from '../features/wareneingang/wareneingangTestServer'
import WareneingangPage from './WareneingangPage'

const warte = vi.hoisted(() => ({ fotos: [] as unknown[], erneut: vi.fn(async () => {}), loesche: vi.fn(async () => {}) }))
vi.mock('../features/wareneingang/fotoWarteschlange', () => ({
    abonniereWartendeFotos: () => () => {}, wartendeFotos: () => warte.fotos, fotoErneutVersuchen: warte.erneut, loescheFoto: warte.loesche,
}))

let id = 600
beforeEach(() => localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++id, name: 'Max Mustermann' })))
afterEach(() => { cleanup(); warte.fotos = []; vi.unstubAllGlobals(); vi.clearAllMocks(); localStorage.clear() })

function Ort() {
    const ort = useLocation()
    return <output>{ort.pathname}{ort.search}{(ort.state as { kamera?: boolean } | null)?.kamera ? ' mit Kamera' : ''}</output>
}
const zeige = () => render(
    <ToastProvider><ConfirmProvider><MemoryRouter initialEntries={['/wareneingang']}>
        <Routes><Route path="/wareneingang" element={<WareneingangPage />} /><Route path="*" element={null} /></Routes><Ort />
    </MemoryRouter></ConfirmProvider></ToastProvider>,
)

it('öffnet die Kamera gleich für einen Lieferschein', async () => {
    testServer()
    zeige()
    await userEvent.click(await screen.findByRole('button', { name: 'Lieferschein scannen' }))
    expect(screen.getByText('/dokumente-scannen?art=LIEFERSCHEIN mit Kamera')).toBeInTheDocument()
})
it('führt aus der Liste zur Kontrolle und nennt Lieferant, Nummer und Weg', async () => {
    testServer({ liste: [lieferung({ id: 7, ausEmail: true }), lieferung({ id: 8, nummer: null, datum: null, lieferantName: 'Schrauben Muster' })] })
    zeige()
    const zeile = await screen.findByRole('button', { name: /Stahlhandel Muster/ })
    expect(zeile).toHaveTextContent('Lieferschein LS-4711 vom 29.12.2026')
    expect(zeile).toHaveTextContent('30.12.2026, per E-Mail')
    expect(screen.getByRole('button', { name: /Schrauben Muster/ })).toHaveTextContent('Lieferschein ohne Nummer')
    await userEvent.click(zeile)
    expect(screen.getByText('/wareneingang/7')).toBeInTheDocument()
})
it('lädt seitenweise nach und zählt mit', async () => {
    const server = testServer({ liste: vieleLieferungen(60) })
    zeige()
    expect(await screen.findByText('25 von 60 Lieferungen')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Mehr laden' }))
    expect(await screen.findByText('50 von 60 Lieferungen')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Mehr laden' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument())
    expect(server.aufrufe.filter(a => a.includes('lieferungen?'))).toHaveLength(3)
    expect(new Set(screen.getAllByText(/^Lieferschein LS-/).map(e => e.textContent)).size).toBe(60)
})
it('sucht auf dem Server, entprellt und ab Seite 1', async () => {
    const server = testServer({ liste: [lieferung({ id: 7 }), lieferung({ id: 8, lieferantName: 'Schrauben Muster' })] })
    zeige()
    await screen.findByRole('button', { name: /Stahlhandel Muster/ })
    await userEvent.type(screen.getByRole('textbox', { name: 'Lieferung suchen' }), 'schraub')
    await waitFor(() => expect(screen.queryByRole('button', { name: /Stahlhandel Muster/ })).not.toBeInTheDocument(), { timeout: 2000 })
    expect(screen.getByRole('button', { name: /Schrauben Muster/ })).toBeInTheDocument()
    expect(server.aufrufe.filter(a => a.includes('suche=schraub'))).toEqual(['GET /api/wareneingang/lieferungen?suche=schraub&page=0&size=25'])
    await userEvent.type(screen.getByRole('textbox', { name: 'Lieferung suchen' }), 'xyz')
    expect(await screen.findByText('Keine Lieferung gefunden.', undefined, { timeout: 2000 })).toBeInTheDocument()
})
it('sagt ohne Netz Bescheid und lädt auf Wunsch neu', async () => {
    const server = testServer()
    server.netz = false
    zeige()
    expect(await screen.findByText(/Keine Verbindung/)).toBeInTheDocument()
    server.netz = true
    await userEvent.click(screen.getByRole('button', { name: 'Neu laden' }))
    expect(await screen.findByRole('button', { name: /Stahlhandel Muster/ })).toBeInTheDocument()
    expect(screen.queryByText(/Keine Verbindung/)).not.toBeInTheDocument()
})
it('unterscheidet leer von laden', async () => {
    testServer({ liste: [] })
    zeige()
    expect(screen.getByRole('status', { name: 'Lieferungen werden geladen' })).toBeInTheDocument()
    expect(await screen.findByText('Alles kontrolliert. Gerade ist keine Lieferung offen.')).toBeInTheDocument()
})
it.each([
    [{ erweitert: false }, 'Die Wareneingangskontrolle ist ausgeschaltet.'],
    [{ darfKontrollieren: false }, 'Du darfst keine Lieferscheine scannen. Wende dich an deinen Administrator.'],
])('zeigt bei %o statt der Liste den Grund', async (stand, satz) => {
    testServer({ stand })
    zeige()
    expect(await screen.findByText(satz)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Lieferschein scannen' })).not.toBeInTheDocument()
})
it('lässt abgewiesene Fotos noch einmal senden oder nach Rückfrage löschen', async () => {
    warte.fotos = [{ id: 'f1', status: 'fehler', fehler: 'Das ist kein Bild.' }, { id: 'f2', status: 'wartet', ohneNetz: true }]
    testServer()
    zeige()
    const kasten = await screen.findByRole('region', { name: 'Fotos auf dem Handy' })
    expect(within(kasten).getByText('Das ist kein Bild.')).toBeInTheDocument()
    expect(within(kasten).getByText('1 Foto wird hochgeladen, sobald du Netz hast.')).toBeInTheDocument()
    await userEvent.click(within(kasten).getByRole('button', { name: 'Erneut versuchen' }))
    expect(warte.erneut).toHaveBeenCalledWith('f1')
    await userEvent.click(within(kasten).getByRole('button', { name: 'Löschen' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }))
    await waitFor(() => expect(warte.loesche).toHaveBeenCalledWith('f1'))
})
