import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useImperativeHandle, type Ref } from 'react'
import { BrowserRouter, Route, Routes, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import type { ScannerHandle } from '../../components/ScannerModal'
import { releaseCameraStream } from '../../services/cameraStreamService'
import { oeffneScanKamera } from './scanWege'
import { useScanKamera } from './useScanKamera'

vi.mock('../../services/cameraStreamService', () => ({ releaseCameraStream: vi.fn() }))

let seitenDa = false
const fragt = vi.fn()

function Kamera({ ref, onClose }: { ref: Ref<ScannerHandle>; onClose: () => void }) {
    useImperativeHandle(ref, () => ({ hatSeiten: () => seitenDa, schliessen: fragt }))
    return <button onClick={onClose}>Kamera zu</button>
}
function Seite() {
    const { offen, oeffnen, schliessen, scannerRef } = useScanKamera()
    return <><p>Liste</p><button onClick={oeffnen}>Scannen</button>{offen && <Kamera ref={scannerRef} onClose={schliessen} />}</>
}
function Start() {
    const navigate = useNavigate()
    return <button onClick={() => oeffneScanKamera(navigate)}>Kachel</button>
}
const zeige = () => render(<BrowserRouter><Routes><Route path="/" element={<Start />} /><Route path="/dokumente-scannen" element={<Seite />} /></Routes></BrowserRouter>)
const zurueckTippen = () => act(async () => {
    const angekommen = new Promise(r => window.addEventListener('popstate', r, { once: true }))
    window.history.back()
    await angekommen
})
const kamera = () => screen.queryByRole('button', { name: 'Kamera zu' })

beforeEach(() => { seitenDa = false; vi.clearAllMocks(); window.history.pushState(null, '', '/') })
afterEach(cleanup)

it('öffnet aus der Kachel die Kamera; zurück führt in die Liste und dann zur Startseite', async () => {
    zeige()
    await userEvent.click(screen.getByRole('button', { name: 'Kachel' }))
    expect(kamera()).toBeInTheDocument()
    await zurueckTippen()
    expect(kamera()).not.toBeInTheDocument()
    expect(screen.getByText('Liste')).toBeInTheDocument()
    expect(releaseCameraStream).toHaveBeenCalled()
    await zurueckTippen()
    expect(screen.getByRole('button', { name: 'Kachel' })).toBeInTheDocument()
})
it('nimmt beim Schließen den eigenen Schritt wieder aus dem Verlauf', async () => {
    zeige()
    await userEvent.click(screen.getByRole('button', { name: 'Kachel' }))
    await userEvent.click(kamera()!)
    expect(kamera()).not.toBeInTheDocument()
    await waitFor(() => expect((window.history.state as { usr?: { kamera?: boolean } }).usr?.kamera).toBeUndefined())
    await zurueckTippen()
    expect(screen.getByRole('button', { name: 'Kachel' })).toBeInTheDocument()
})
it('fragt nach, statt aufgenommene Seiten bei „Zurück“ zu verlieren', async () => {
    zeige()
    await userEvent.click(screen.getByRole('button', { name: 'Kachel' }))
    seitenDa = true
    await zurueckTippen()
    expect(kamera()).toBeInTheDocument()
    expect(fragt).toHaveBeenCalledTimes(1)
})
it('öffnet die Kamera nicht von selbst, wenn iOS die App neu lädt', async () => {
    zeige()
    await userEvent.click(screen.getByRole('button', { name: 'Kachel' }))
    cleanup()
    zeige()
    expect(screen.getByText('Liste')).toBeInTheDocument()
    expect(kamera()).not.toBeInTheDocument()
})
