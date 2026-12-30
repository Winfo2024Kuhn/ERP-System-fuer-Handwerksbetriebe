import 'fake-indexeddb/auto'
import { act, cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/ui/toast'
import type { Scan } from './scan'
import { meldeStand, scanSeiteOffen } from './scanBeobachter'
import { ScanImHintergrund } from './ScanImHintergrund'
import { testServer } from './scanTestServer'
import { scan } from './testdaten'

let id = 500
beforeEach(() => {
    localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 7, name: 'Max Mustermann' }))
    testServer()
    render(<ToastProvider><MemoryRouter initialEntries={['/projekte']}><ScanImHintergrund /><Ort /></MemoryRouter></ToastProvider>)
})
afterEach(() => { cleanup(); vi.unstubAllGlobals(); localStorage.clear() })

function Ort() {
    const ort = useLocation()
    return <span data-testid="ort">{ort.pathname + ort.search}</span>
}
/** Hochgeladen, und das Programm hat fertig gelesen. */
function gelesen(...teile: Partial<Scan>[]) {
    const scans = teile.map(teil => scan({ id: ++id, ...teil }))
    act(() => {
        meldeStand(scans.map(s => ({ ...s, stand: 'WIRD_GELESEN' as const })))
        meldeStand(scans)
    })
    return scans.map(s => s.id)
}
const OFFEN: Partial<Scan> = { stand: 'LIEFERANT_OFFEN', nummer: 'LS-2', lieferantId: null, lieferantName: null }
const ort = () => screen.getByTestId('ort')

it('sagt kurz Bescheid, wenn alles erkannt ist', () => {
    gelesen({ nummer: 'LS-4712' })
    expect(screen.getByRole('status')).toHaveTextContent('Lieferschein LS-4712 von Stahlhandel Muster ist abgelegt.')
})
it('öffnet über „Ansehen“ genau den Scan, der etwas braucht', async () => {
    const [nummer] = gelesen(OFFEN)
    expect(screen.getByRole('alert')).toHaveTextContent('Lieferschein LS-2: Lieferant auswählen')
    await userEvent.click(screen.getByRole('button', { name: 'Ansehen' }))
    expect(ort()).toHaveTextContent(`/dokumente-scannen?scan=${nummer}`)
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
})
it('zeigt bei einer Ablehnung den Satz vom Server und bleibt auf der Seite', () => {
    gelesen({ stand: 'NICHT_ERLAUBT', meldung: 'Das ist eine Rechnung. Rechnungen darfst du nicht scannen. Wende dich an deinen Administrator.' })
    expect(screen.getByRole('alert')).toHaveTextContent('Rechnungen darfst du nicht scannen. Wende dich an deinen Administrator.')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(ort()).toHaveTextContent('/projekte')
})
it('fasst zusammen, statt zu stapeln, auch wenn es nacheinander kommt', async () => {
    gelesen({}, {}, {})
    expect(screen.getByRole('status')).toHaveTextContent('3 Scans fertig')
    gelesen(OFFEN)
    gelesen({ stand: 'ART_OFFEN', artName: null, nummer: null })
    expect(screen.getAllByRole('alert')).toHaveLength(1)
    expect(screen.getByRole('alert')).toHaveTextContent('2 Scans brauchen dich noch')
    await userEvent.click(screen.getByRole('button', { name: 'Ansehen' }))
    expect(ort().textContent).toBe('/dokumente-scannen')
    // Weggetippte zählen beim nächsten nicht mehr mit.
    gelesen(OFFEN)
    expect(await screen.findByText('Lieferschein LS-2: Lieferant auswählen')).toBeInTheDocument()
})
it('schweigt, solange die Scan-Seite offen ist', () => {
    const zu = scanSeiteOffen()
    gelesen({}, OFFEN)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    zu()
})
it('führt vom gelesenen Lieferschein direkt zur Kontrolle der Ware', async () => {
    gelesen({ nummer: 'LS-1', lieferungId: 77 })
    expect(screen.getByRole('status')).toHaveTextContent('Lieferschein LS-1 von Stahlhandel Muster ist abgelegt.')
    await userEvent.click(screen.getByRole('button', { name: 'Ware kontrollieren' }))
    expect(ort()).toHaveTextContent('/wareneingang/77')
})
it('führt bei mehreren Lieferungen in die Liste', async () => {
    gelesen({ lieferungId: 77 }, { lieferungId: 78 })
    await userEvent.click(screen.getByRole('button', { name: 'Ware kontrollieren' }))
    expect(ort().textContent).toBe('/wareneingang')
})
it('bietet ohne offene Lieferung keine Kontrolle an', () => {
    gelesen({ nummer: 'LS-1' })
    expect(screen.queryByRole('button', { name: 'Ware kontrollieren' })).not.toBeInTheDocument()
})
