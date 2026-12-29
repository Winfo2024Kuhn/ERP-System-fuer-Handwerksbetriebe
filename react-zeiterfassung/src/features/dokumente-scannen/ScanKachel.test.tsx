import 'fake-indexeddb/auto'
import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { ScanKachel } from './ScanKachel'
import { meldeStand } from './scanBeobachter'
import { testServer } from './scanTestServer'
import { rechte, scan } from './testdaten'

const wartend = vi.hoisted(() => ({ scans: [] as unknown[] }))
vi.mock('./scanWarteschlange', () => ({ abonniereLokaleScans: () => () => {}, lokaleScans: () => wartend.scans, beiHochgeladen: () => () => {} }))

let id = 50
beforeEach(() => localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++id, name: 'Max Mustermann' })))
afterEach(() => { cleanup(); wartend.scans = []; vi.unstubAllGlobals(); localStorage.clear() })

function Ort() {
    const ort = useLocation()
    return <output>{ort.pathname}{(ort.state as { kamera?: boolean } | null)?.kamera ? ' mit Kamera' : ''}</output>
}
const zeige = () => render(<MemoryRouter><ScanKachel /><Ort /></MemoryRouter>)

it('nennt, was man scannen darf, und öffnet gleich die Kamera', async () => {
    testServer()
    zeige()
    await userEvent.click(await screen.findByRole('button', { name: /Dokumente scannen.*Lieferscheine/ }))
    expect(screen.getByText('/dokumente-scannen mit Kamera')).toBeInTheDocument()
})
it('fehlt ohne Scan-Recht', async () => {
    const server = testServer({ rechte: rechte({ darfScannen: false, arten: [] }) })
    zeige()
    await waitFor(() => expect(server.aufrufe).toHaveLength(1))
    expect(screen.queryByRole('button')).not.toBeInTheDocument()
})
it('weist auf nicht angenommene Scans hin und führt dafür in die Liste', async () => {
    testServer({ rechte: rechte({ nichtAngenommen: 1 }) })
    zeige()
    await userEvent.click(await screen.findByRole('button', { name: '1 Scan nicht angenommen' }))
    expect(screen.getByText('/dokumente-scannen')).toBeInTheDocument()
})
it('bleibt ohne Netz sichtbar, wenn die Rechte schon einmal geladen waren', async () => {
    testServer()
    zeige()
    await screen.findByRole('button')
    await new Promise(r => setTimeout(r, 20))
    cleanup()
    vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('offline') }))
    zeige()
    expect(await screen.findByRole('button', { name: /Dokumente scannen/ })).toBeInTheDocument()
})
it('zeigt, was noch auf dem Handy liegt, und führt dafür in die Liste', async () => {
    wartend.scans = [{ status: 'wartet', ohneNetz: true }, { status: 'wartet', ohneNetz: true }, { status: 'fehler' }]
    testServer()
    zeige()
    expect(await screen.findByRole('button', { name: '2 Scans warten auf Netz' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '1 Scan konnte nicht hochgeladen werden' }))
    expect(screen.getByText('/dokumente-scannen')).toBeInTheDocument()
})
it('schweigt, solange der Scan gerade hochgeladen wird', async () => {
    wartend.scans = [{ status: 'wartet', ohneNetz: false }]
    testServer()
    zeige()
    await screen.findByRole('button', { name: /Dokumente scannen/ })
    expect(screen.queryByText(/Netz/)).not.toBeInTheDocument()
})
it('verschweigt nicht hochgeladene Scans auch ohne Scan-Recht nicht', async () => {
    wartend.scans = [{ status: 'fehler' }]
    testServer({ rechte: rechte({ darfScannen: false, arten: [] }) })
    zeige()
    expect(await screen.findByRole('button', { name: '1 Scan konnte nicht hochgeladen werden' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Dokumente scannen/ })).not.toBeInTheDocument()
})
it('zieht den Hinweis nach, sobald ein Scan nicht angenommen wurde', async () => {
    const server = testServer()
    zeige()
    await screen.findByRole('button', { name: /Dokumente scannen/ })
    server.rechte = rechte({ nichtAngenommen: 1 })
    act(() => {
        meldeStand([scan({ id: 900, stand: 'WIRD_GELESEN' })])
        meldeStand([scan({ id: 900, stand: 'NICHT_ERLAUBT' })])
    })
    expect(await screen.findByRole('button', { name: '1 Scan nicht angenommen' })).toBeInTheDocument()
})
