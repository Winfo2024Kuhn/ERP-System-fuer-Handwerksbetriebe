import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import BelegPositionenAuswahlPage from './BelegPositionenAuswahlPage'
import { ToastProvider } from '../components/ui/toast'
import { istScanSeiteOffen } from '../features/dokumente-scannen/scanBeobachter'
import { scan } from '../features/dokumente-scannen/testdaten'

const json = (daten: unknown, status = 200) => new Response(JSON.stringify(daten), { status })
const POSITIONEN = [
    { id: 11, beschreibung: 'Schrauben M8', menge: 2, einheit: 'Pack', einzelpreis: 5, betragNetto: null, betragBrutto: 11.9, mwstSatz: 19, istFuerFirma: false },
    { id: 12, beschreibung: 'Schokolade', menge: 1, einheit: 'Stück', einzelpreis: 2, betragNetto: null, betragBrutto: 2.14, mwstSatz: 7, istFuerFirma: false },
]
const beleg = (teil = {}) => ({ id: 5, kiAnalyseStatus: 'DONE', belegNummer: 'B-1', positionen: POSITIONEN, kiFehlerText: null, ...teil })

let aufrufe: { art: string; pfad: string; body?: unknown }[] = []
function server(antworten: Record<string, () => Response>) {
    aufrufe = []
    vi.stubGlobal('fetch', vi.fn(async (url: string, init?: RequestInit) => {
        const art = init?.method ?? 'GET'
        aufrufe.push({ art, pfad: url, body: init?.body ? JSON.parse(String(init.body)) : undefined })
        const antwort = antworten[`${art} ${url}`]
        if (!antwort) throw new TypeError('Failed to fetch')
        return antwort()
    }))
}
const BELEG = 'GET /api/buchhaltung/mobile/belege/5'
const zeige = () => render(
    <ToastProvider><MemoryRouter initialEntries={['/belege/5/positionen']}><Routes>
        <Route path="/belege/:id/positionen" element={<BelegPositionenAuswahlPage />} />
        <Route path="/dokumente-scannen" element={<p>Liste</p>} />
    </Routes></MemoryRouter></ToastProvider>,
)
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

it('speichert die angehakten Positionen und zeigt die Summe sofort', async () => {
    server({ [BELEG]: () => json(beleg()), 'PUT /api/buchhaltung/mobile/belege/5/positionen': () => json(beleg()) })
    zeige()
    await userEvent.click(await screen.findByRole('checkbox', { name: /Schrauben M8/ }))
    expect(screen.getByText('1 von 2 ausgewählt')).toBeInTheDocument()
    expect(screen.getByText(/^10,00\s€$/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
    expect(await screen.findByText('Auswahl gespeichert.')).toBeInTheDocument()
    expect(screen.getByText('Liste')).toBeInTheDocument()
    expect(aufrufe).toContainEqual({ art: 'PUT', pfad: '/api/buchhaltung/mobile/belege/5/positionen', body: { firmaPositionIds: [11] } })
})
it('fragt nach einer Ablehnung nicht weiter und zeigt den Satz vom Server', async () => {
    server({ [BELEG]: () => json({ message: 'Du darfst Belege nicht sehen. Wende dich an deinen Administrator.' }, 403) })
    zeige()
    expect(await screen.findByText('Du darfst Belege nicht sehen. Wende dich an deinen Administrator.')).toBeInTheDocument()
    await new Promise(r => setTimeout(r, 2200))
    expect(aufrufe).toHaveLength(1)
    await userEvent.click(screen.getByRole('button', { name: 'Zurück' }))
    expect(screen.getByText('Liste')).toBeInTheDocument()
})
it('fragt ohne Netz weiter, bis die Positionen da sind', async () => {
    const antworten: Record<string, () => Response> = {}
    server(antworten)
    zeige()
    expect(await screen.findByText(/Keine Verbindung/)).toBeInTheDocument()
    antworten[BELEG] = () => json(beleg())
    expect(await screen.findByRole('checkbox', { name: /Schrauben M8/ }, { timeout: 4000 })).toBeInTheDocument()
})
it.each([['FAILED', 'java.net.SocketTimeoutException: x'], ['DONE', null]])('bietet ohne Positionen (%s) „Ganz für die Firma“ an, ohne technischen Fehlertext', async (kiAnalyseStatus, kiFehlerText) => {
    server({
        [BELEG]: () => json(beleg({ kiAnalyseStatus, kiFehlerText, positionen: [] })),
        'GET /api/scans/5': () => json(scan({ id: 5, art: 'BELEG', stand: 'POSITIONEN_OFFEN', lieferantId: null, aufteilung: 'TEILWEISE', version: 3 })),
        'PUT /api/scans/5': () => json(scan({ id: 5, art: 'BELEG', version: 4 })),
    })
    zeige()
    expect(await screen.findByText('Keine Positionen gelesen')).toBeInTheDocument()
    expect(screen.getByText('Du kannst es auch dem Büro überlassen.')).toBeInTheDocument()
    expect(screen.queryByText(/Exception|am PC/)).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Ganz für die Firma' }))
    await waitFor(() => expect(aufrufe).toContainEqual({ art: 'PUT', pfad: '/api/scans/5', body: { art: 'BELEG', lieferantId: null, aufteilung: 'VOLLSTAENDIG', version: 3 } }))
    expect(await screen.findByText('Liste')).toBeInTheDocument()
})
it('bleibt bei „Ganz für die Firma“ stehen und nennt den Grund, wenn das Büro schneller war', async () => {
    server({
        [BELEG]: () => json(beleg({ positionen: [] })),
        'GET /api/scans/5': () => json(scan({ id: 5, art: 'BELEG', aufteilung: 'TEILWEISE', version: 3 })),
        'PUT /api/scans/5': () => json({ message: 'Das Büro hat den Beleg schon geprüft.' }, 409),
    })
    zeige()
    await userEvent.click(await screen.findByRole('button', { name: 'Ganz für die Firma' }))
    expect(await screen.findByText('Das Büro hat den Beleg schon geprüft.')).toBeInTheDocument()
    expect(screen.queryByText('Liste')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Ganz für die Firma' })).toBeEnabled()
})
it('gilt als Scan-Seite, damit nicht noch ein Hinweis dazukommt', async () => {
    server({ [BELEG]: () => json(beleg()) })
    zeige()
    await screen.findByRole('checkbox', { name: /Schrauben M8/ })
    expect(istScanSeiteOffen()).toBe(true)
    cleanup()
    expect(istScanSeiteOffen()).toBe(false)
})
it('behält die Auswahl, wenn das Speichern scheitert', async () => {
    server({ [BELEG]: () => json(beleg()), 'PUT /api/buchhaltung/mobile/belege/5/positionen': () => json({ message: 'Das Büro hat den Beleg schon geprüft.' }, 409) })
    zeige()
    await userEvent.click(await screen.findByRole('checkbox', { name: /Schrauben M8/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
    expect(await screen.findByText('Das Büro hat den Beleg schon geprüft.')).toBeInTheDocument()
    expect(screen.getByRole('checkbox', { name: /Schrauben M8/ })).toBeChecked()
})
