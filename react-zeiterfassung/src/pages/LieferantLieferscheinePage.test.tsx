import { render, screen, fireEvent } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Routes, Route, useLocation } from 'react-router-dom'
import 'fake-indexeddb/auto'
import { beforeEach, afterEach, it, expect, vi } from 'vitest'
import { ToastProvider } from '../components/ui/toast'
import LieferantLieferscheinePage from './LieferantLieferscheinePage'
import LieferantReklamationCreatePage from './LieferantReklamationCreatePage'
import { LieferantReklamationDetailPage } from './LieferantReklamationDetailPage'
const reklamation = { id: 1, erstelltAm: '2026-09-01T10:00:00', beschreibung: 'Testreklamation', status: 'OFFEN', erstellerName: 'Max Mustermann', bilder: [] }
beforeEach(() => { vi.stubGlobal('alert', vi.fn()); vi.stubGlobal('fetch', vi.fn(async (url, options) => {
 if (options?.method === 'POST') return new Response('{}', { status: 500 })
 return new Response(JSON.stringify(String(url).includes('/api/reklamationen/1') ? reklamation : String(url).match(/lieferanten\/1\?/) ? { id: 1, lieferantenname: 'Testbetrieb' } : []), { status: 200 })
})); URL.createObjectURL = vi.fn(() => 'blob:test'); URL.revokeObjectURL = vi.fn() })
afterEach(() => vi.unstubAllGlobals())
it('meldet fehlende Reklamationsbeschreibung vor dem Speichern', async () => {
 const user = userEvent.setup()
 render(<MemoryRouter initialEntries={['/lieferanten/1']}><ToastProvider><Routes><Route path="/lieferanten/:lieferantId" element={<LieferantReklamationCreatePage />} /></Routes></ToastProvider></MemoryRouter>)
 await user.click(screen.getByRole('button', { name: 'Speichern' }))
 expect(await screen.findByRole('alert')).toHaveTextContent(/Beschreibung/)
 expect(fetch).not.toHaveBeenCalledWith(expect.anything(), expect.objectContaining({ method: 'POST' }))
 expect(window.alert).not.toHaveBeenCalled()
})
it('meldet auch HTTP-Fehler beim Bilderupload in einer Reklamation', async () => {
 const { container } = render(<MemoryRouter initialEntries={['/reklamation/1']}><ToastProvider><Routes><Route path="/reklamation/:id" element={<LieferantReklamationDetailPage />} /></Routes></ToastProvider></MemoryRouter>)
 await screen.findByText('Testreklamation')
 fireEvent.change(container.querySelector('input[type=file]')!, { target: { files: [new File(['dummy'], 'test.png', { type: 'image/png' })] } })
 expect(await screen.findByRole('alert')).toHaveTextContent(/Hochladen/)
 expect(window.alert).not.toHaveBeenCalled()
})
it.each([['Lieferscheine', LieferantLieferscheinePage], ['Reklamation', LieferantReklamationDetailPage], ['Neue Reklamation', LieferantReklamationCreatePage]] as const)('%s meldet einen Ladefehler sichtbar', async (_label, Page) => {
 vi.mocked(fetch).mockResolvedValue(new Response('{}', { status: 500 }))
 render(<MemoryRouter initialEntries={['/1/1']}><ToastProvider><Routes><Route path="/:lieferantId/:id" element={<Page />} /></Routes></ToastProvider></MemoryRouter>)
 expect((await screen.findAllByRole('alert'))[0]).toHaveTextContent(/geladen|laden/)
})
it('meldet Teilfehler nach dem Anlegen und öffnet den bestehenden Datensatz statt ein Duplikat anzulegen', async () => {
 vi.mocked(fetch).mockImplementation(async (url, options) => new Response(JSON.stringify(options?.method === 'POST' ? (String(url).includes('/bilder') ? {} : { id: 1 }) : []), { status: options?.method === 'POST' && String(url).includes('/bilder') ? 500 : 200 }))
 const user = userEvent.setup()
 const { container } = render(<MemoryRouter initialEntries={['/lieferanten/1']}><ToastProvider><Routes><Route path="/lieferanten/:lieferantId" element={<LieferantReklamationCreatePage />} /><Route path="/reklamationen/:id" element={<div>Bestehende Reklamation</div>} /></Routes></ToastProvider></MemoryRouter>)
 await user.type(screen.getByPlaceholderText('Was ist beschädigt oder fehlt?'), 'Testschaden')
 fireEvent.change(container.querySelector('input[type=file]')!, { target: { files: [new File(['dummy'], 'test.png', { type: 'image/png' })] } })
 await user.click(screen.getByRole('button', { name: 'Speichern' }))
 expect(await screen.findByRole('alert')).toHaveTextContent(/Reklamation.*gespeichert.*Bilder/)
 expect(screen.getByText('Bestehende Reklamation')).toBeVisible()
 expect(vi.mocked(fetch).mock.calls.filter(([url, options]) => options?.method === 'POST' && String(url).includes('/lieferant/'))).toHaveLength(1)
})

function Ziel() {
 const ort = useLocation()
 return <output>{ort.pathname + ort.search} {JSON.stringify(ort.state)}</output>
}
const zeigeLieferscheine = (dokumente: object[] = [], arten: object[] = [{ typ: 'LIEFERSCHEIN', name: 'Lieferschein' }]) => {
 vi.mocked(fetch).mockImplementation(async url => new Response(JSON.stringify(
  String(url).endsWith('/rechte') ? { darfScannen: arten.length > 0, arten, darfAufteilen: false, nichtAngenommen: 0 }
   : String(url).includes('/dokumente?') ? dokumente
    : { id: 1, lieferantenname: 'Stahlhandel Muster' })))
 return render(<MemoryRouter initialEntries={['/lieferanten/1']}><ToastProvider><Routes><Route path="/lieferanten/:lieferantId" element={<LieferantLieferscheinePage />} /><Route path="/dokumente-scannen" element={<Ziel />} /></Routes></ToastProvider></MemoryRouter>)
}
it('scannt über „Dokumente scannen“ mit feststehendem Lieferanten', async () => {
 zeigeLieferscheine()
 await screen.findByText('Stahlhandel Muster')
 await userEvent.click(await screen.findByRole('button', { name: 'Scannen' }))
 expect(screen.getByRole('status')).toHaveTextContent('/dokumente-scannen?art=LIEFERSCHEIN&lieferantId=1')
 expect(screen.getByRole('status')).toHaveTextContent('"lieferantName":"Stahlhandel Muster","kamera":true')
})
it('bietet Scannen nur mit dem Recht für Lieferscheine an', async () => {
 zeigeLieferscheine([{ id: 5, uploadDatum: '2026-12-01T08:00:00', hatDatei: true, geschaeftsdaten: { dokumentNummer: 'LS-1' } }], [{ typ: 'ANGEBOT', name: 'Angebot' }])
 await screen.findByRole('button', { name: /LS-1/ })
 expect(screen.queryByRole('button', { name: 'Scannen' })).not.toBeInTheDocument()
})
it('öffnet auch Lieferscheine, deren Datei am Beleg liegt', async () => {
 zeigeLieferscheine([
  { id: 5, uploadDatum: '2026-12-01T08:00:00', hatDatei: true, geschaeftsdaten: { dokumentNummer: 'LS-1' } },
  { id: 6, uploadDatum: '2026-12-01T08:00:00', hatDatei: false, geschaeftsdaten: { dokumentNummer: 'LS-2' } },
 ])
 expect(await screen.findByRole('button', { name: /LS-2/ })).toBeDisabled()
 await userEvent.click(screen.getByRole('button', { name: /LS-1/ }))
 expect(fetch).toHaveBeenCalledWith('/api/lieferanten/1/dokumente/5/download')
})
