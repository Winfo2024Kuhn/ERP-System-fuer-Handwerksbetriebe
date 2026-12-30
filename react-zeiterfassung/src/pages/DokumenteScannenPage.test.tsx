import 'fake-indexeddb/auto'
import { act, cleanup, render, screen, waitFor, within } from '@testing-library/react'
import type { Ref } from 'react'
import userEvent from '@testing-library/user-event'
import { BrowserRouter, MemoryRouter, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import DokumenteScannenPage from './DokumenteScannenPage'
import type { ScannerHandle } from '../components/ScannerModal'
import { ConfirmProvider } from '../components/ui/confirm-dialog'
import { ToastProvider } from '../components/ui/toast'
import { testServer } from '../features/dokumente-scannen/scanTestServer'
import { BELEG, LIEFERSCHEIN, RECHNUNG, rechte, scan } from '../features/dokumente-scannen/testdaten'
import { oeffneScan } from '../features/dokumente-scannen/scanWege'
import { beendeBeobachter } from '../features/dokumente-scannen/scanBeobachter'
import { beendeScanUebertragung } from '../features/dokumente-scannen/scanWarteschlange'

const kamera = vi.hoisted(() => ({ hatSeiten: false }))
vi.mock('../components/ScannerModal', async () => {
    const { useImperativeHandle } = await import('react')
    return {
        default: function KameraAttrappe({ ref, onSave, onClose }: { ref: Ref<ScannerHandle>; onSave: (f: File, v: Blob) => Promise<void>; onClose: () => void }) {
            useImperativeHandle(ref, () => ({ hatSeiten: () => kamera.hatSeiten, schliessen: onClose }))
            return (
                <div role="dialog" aria-label="Dokument scannen">
                    <button onClick={() => void onSave(new File(['%PDF'], 'Scan.pdf', { type: 'application/pdf' }), new Blob(['x'])).then(onClose)}>Aufnahme speichern</button>
                    <button onClick={onClose}>Kamera zu</button>
                </div>
            )
        },
    }
})

function Adresse() {
    const ort = useLocation()
    return <output data-testid="adresse">{ort.pathname + ort.search}</output>
}
function zeige(pfad: string | { pathname: string; search?: string; state?: unknown } = '/dokumente-scannen') {
    return render(
        <ToastProvider><ConfirmProvider><MemoryRouter initialEntries={['/', pfad]}>
            <Adresse />
            <Routes>
                <Route path="/dokumente-scannen" element={<DokumenteScannenPage />} />
                <Route path="*" element={<p>andere Seite</p>} />
            </Routes>
        </MemoryRouter></ConfirmProvider></ToastProvider>,
    )
}

// jsdom kennt beides nicht, das Bottom-Sheet (vaul) fragt danach.
HTMLElement.prototype.setPointerCapture ??= () => {}
HTMLElement.prototype.releasePointerCapture ??= () => {}

const ANGEBOT = { typ: 'ANGEBOT', name: 'Angebot' }

let nummer = 100
/** Jeder Test bekommt eigene Nummern: Die Seite merkt sich über die Sitzung, worauf sie wartet. */
const neu = () => ++nummer

beforeEach(() => {
    localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 7, name: 'Max Mustermann' }))
})
afterEach(() => {
    cleanup()
    beendeScanUebertragung()
    beendeBeobachter()
    kamera.hatSeiten = false
    vi.useRealTimers()
    vi.unstubAllGlobals()
    localStorage.clear()
})

describe('Liste', () => {
    it('sagt vorab, was man scannen darf, und zeigt je Scan Art, Lieferant und Stand', async () => {
        testServer({ scans: [
            scan({ id: neu(), stand: 'LIEFERANT_OFFEN', art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-2', lieferantId: null, lieferantName: null, gelesenerLieferant: 'Stahl Muster' }),
            scan({ id: 1, stand: 'FERTIG', art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-1', lieferantId: 3, lieferantName: 'Stahlhandel Muster' }),
        ] })
        zeige()
        expect(await screen.findByText('Du darfst scannen: Lieferscheine')).toBeInTheDocument()
        const offen = await screen.findByRole('button', { name: /Lieferschein LS-2/ })
        expect(within(offen).getByText('Lieferant auswählen')).toBeInTheDocument()
        expect(within(offen).getByText(/^Gelesen: „Stahl Muster“/)).toBeInTheDocument()
        expect(within(screen.getByRole('button', { name: /Lieferschein LS-1/ })).getByText('Liegt beim Lieferanten')).toBeInTheDocument()
    })

    it('erklärt den leeren Zustand', async () => {
        testServer()
        zeige()
        expect(await screen.findByText('Du hast noch nichts gescannt')).toBeInTheDocument()
    })

    it('zeigt einen Ladefehler mit „Neu laden“ statt einer leeren Liste', async () => {
        const server = testServer({ scans: [scan({ id: 1, artName: 'Lieferschein', nummer: 'LS-1' })] })
        server.sonder.set('GET /api/scans', () => new Response('{}', { status: 500 }))
        zeige()
        expect(await screen.findByText('Deine Scans konnten nicht geladen werden.')).toBeInTheDocument()
        expect(screen.queryByText('Du hast noch nichts gescannt')).not.toBeInTheDocument()
        server.sonder.clear()
        await userEvent.click(screen.getByRole('button', { name: 'Neu laden' }))
        expect(await screen.findByRole('button', { name: /LS-1/ })).toBeInTheDocument()
    })

    it('lädt ältere Scans erst auf Wunsch nach', async () => {
        testServer({ scans: Array.from({ length: 30 }, (_, i) => scan({ id: 30 - i, artName: 'Lieferschein', nummer: `Nr-${30 - i}` })) })
        zeige()
        await screen.findByRole('button', { name: /Nr-30/ })
        expect(screen.queryByRole('button', { name: /Nr-5\D/ })).not.toBeInTheDocument()
        await userEvent.click(screen.getByRole('button', { name: 'Mehr laden' }))
        expect(await screen.findByRole('button', { name: /Nr-1\D/ })).toBeInTheDocument()
        expect(screen.queryByRole('button', { name: 'Mehr laden' })).not.toBeInTheDocument()
    })

    it('öffnet ohne Scan-Recht keine Kamera und sagt, an wen man sich wendet', async () => {
        testServer({ rechte: rechte({ darfScannen: false, arten: [] }) })
        zeige()
        expect(await screen.findByText(/Wende dich an deinen Administrator/)).toBeInTheDocument()
        expect(screen.queryByRole('button', { name: 'Scannen' })).not.toBeInTheDocument()
    })
})

describe('Scannen', () => {
    it('schließt bei entzogenem Recht die Kamera, sagt was mit den Seiten ist, und lässt die Seite bedienbar', async () => {
        const server = testServer()
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: 'Scannen' }))
        kamera.hatSeiten = true
        server.rechte = rechte({ darfScannen: false, arten: [] })
        act(() => { document.dispatchEvent(new Event('visibilitychange')) })
        expect(await screen.findByText(/Deine fotografierten Seiten wurden nicht gespeichert/)).toBeInTheDocument()
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
        expect(document.querySelector('[inert]')).toBeNull()
    })

    it('entfernt einen Scan, den es nicht mehr gibt, und fragt nicht weiter nach', async () => {
        const server = testServer({ scans: [scan({ id: neu(), stand: 'WIRD_GELESEN', artName: null, nummer: null })] })
        zeige()
        expect(await screen.findByText('Gespeichert, wird gelesen …')).toBeInTheDocument()
        server.scans = []
        expect(await screen.findByText('Du hast noch nichts gescannt', {}, { timeout: 4000 })).toBeInTheDocument()
        const danach = server.aufrufe.length
        await new Promise(r => setTimeout(r, 2500))
        expect(server.aufrufe).toHaveLength(danach)
    })

    it('zeigt den Scan sofort und meldet ihn fertig, sobald er gelesen ist', async () => {
        const server = testServer()
        const id = neu()
        server.nachUpload = () => scan({ id, stand: 'WIRD_GELESEN', art: null, artName: null, nummer: null, lieferantId: null, lieferantName: null })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: 'Scannen' }))
        await userEvent.click(screen.getByRole('button', { name: 'Aufnahme speichern' }))
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
        expect(await screen.findByText('Gespeichert, wird gelesen …')).toBeInTheDocument()
        expect(screen.getByText('Du kannst weiterarbeiten. Wir sagen dir Bescheid, wenn der Scan gelesen ist.')).toBeInTheDocument()
        server.scans = [scan({ id, stand: 'FERTIG', art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-9', lieferantId: 3, lieferantName: 'Stahlhandel Muster' })]
        expect(await screen.findByText('Liegt beim Lieferanten', {}, { timeout: 4000 })).toBeInTheDocument()
        expect(screen.getByRole('status', { name: 'Stand deiner Scans' })).toHaveTextContent('Lieferschein LS-9: Liegt beim Lieferanten')
    })

    it('gibt Lieferant und Art vom Lieferanten aus mit', async () => {
        const server = testServer()
        const id = neu()
        server.nachUpload = () => scan({ id, stand: 'WIRD_GELESEN' })
        zeige({ pathname: '/dokumente-scannen', search: '?art=LIEFERSCHEIN&lieferantId=3', state: { lieferantName: 'Stahlhandel Muster' } })
        expect(await screen.findByText(/Stahlhandel Muster/)).toBeInTheDocument()
        await userEvent.click(screen.getByRole('button', { name: 'Scannen' }))
        await userEvent.click(screen.getByRole('button', { name: 'Aufnahme speichern' }))
        await waitFor(() => expect(server.aufrufe.some(a => a.art === 'POST')).toBe(true))
        const daten = server.aufrufe.find(a => a.art === 'POST')!.body as FormData
        expect(daten.get('lieferantId')).toBe('3')
        expect(daten.get('art')).toBe('LIEFERSCHEIN')
    })

    it('zeigt einen abgelehnten Upload mit Grund, „Erneut versuchen“ und „Löschen“', async () => {
        const server = testServer()
        server.sonder.set('POST /api/scans', () => new Response(JSON.stringify({ message: 'Die Datei ist beschädigt.' }), { status: 400 }))
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: 'Scannen' }))
        await userEvent.click(screen.getByRole('button', { name: 'Aufnahme speichern' }))
        expect(await screen.findByText('Die Datei ist beschädigt.')).toBeInTheDocument()
        expect(screen.getByRole('button', { name: 'Erneut versuchen' })).toBeInTheDocument()
        await userEvent.click(screen.getByRole('button', { name: 'Löschen' }))
        await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Löschen' }))
        await waitFor(() => expect(screen.queryByText('Die Datei ist beschädigt.')).not.toBeInTheDocument())
    })
})

describe('Nicht angenommen', () => {
    const abgelehnt = (id: number) => scan({
        id, stand: 'NICHT_ERLAUBT', art: 'RECHNUNG', artName: 'Rechnung', nummer: null, lieferantId: null, lieferantName: null,
        meldung: 'Das ist eine Rechnung. Rechnungen darfst du nicht scannen. Wende dich an deinen Administrator.',
    })

    async function scanneUndWerdeAbgelehnt(server: ReturnType<typeof testServer>) {
        const id = neu()
        server.nachUpload = () => abgelehnt(id)
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: 'Scannen' }))
        await userEvent.click(screen.getByRole('button', { name: 'Aufnahme speichern' }))
        return { id, dialog: await screen.findByRole('dialog', { name: 'Nicht angenommen' }) }
    }

    it('öffnet die Meldung von selbst; „Verstanden“ räumt den Scan weg', async () => {
        const server = testServer()
        const { id, dialog } = await scanneUndWerdeAbgelehnt(server)
        expect(within(dialog).getByText(/Rechnungen darfst du nicht scannen/)).toBeInTheDocument()
        await userEvent.click(within(dialog).getByRole('button', { name: 'Verstanden' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({ art: 'POST', pfad: `/api/scans/${id}/gesehen` })))
        expect(await screen.findByText('Du hast noch nichts gescannt')).toBeInTheDocument()
    })

    it('nimmt den Scan bei falscher Erkennung mit einem Tipp doch an', async () => {
        const server = testServer()
        const { id, dialog } = await scanneUndWerdeAbgelehnt(server)
        await userEvent.click(within(dialog).getByRole('button', { name: /Das ist ein Lieferschein/ }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({
            art: 'PUT', pfad: `/api/scans/${id}`, body: { art: 'LIEFERSCHEIN', lieferantId: null, aufteilung: 'VOLLSTAENDIG', version: 0 },
        })))
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Nicht angenommen' })).not.toBeInTheDocument())
    })

    it('drängt sich beim Öffnen der App nicht auf, die rote Karte öffnet die Meldung', async () => {
        testServer({ scans: [abgelehnt(neu())], rechte: rechte({ arten: [LIEFERSCHEIN, ANGEBOT] }) })
        zeige()
        const karte = await screen.findByRole('button', { name: /Nicht angenommen/ })
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
        await userEvent.click(karte)
        const dialog = await screen.findByRole('dialog', { name: 'Nicht angenommen' })
        await userEvent.click(within(dialog).getByRole('button', { name: /Falsch erkannt/ }))
        expect(within(dialog).getByRole('button', { name: 'Das ist ein Lieferschein' })).toBeInTheDocument()
        expect(within(dialog).getByRole('button', { name: 'Das ist ein Angebot' })).toBeInTheDocument()
    })

    it('bietet die abgelehnte Art nie als Ausweg an, auch wenn der Server sie als erlaubt nennt', async () => {
        const server = testServer({ rechte: rechte({ arten: [LIEFERSCHEIN, RECHNUNG] }) })
        const { dialog } = await scanneUndWerdeAbgelehnt(server)
        expect(within(dialog).getByRole('button', { name: 'Falsch erkannt? Das ist ein Lieferschein' })).toBeInTheDocument()
        expect(within(dialog).queryByRole('button', { name: /eine Rechnung|Art auswählen/ })).not.toBeInTheDocument()
    })
})

describe('Aus dem Hinweis geöffnet', () => {
    it('zeigt den nicht angenommenen Scan gleich als Meldung; weggewischt bleibt die Liste', async () => {
        const id = neu()
        testServer({ scans: [scan({ id, stand: 'NICHT_ERLAUBT', art: 'RECHNUNG', artName: 'Rechnung', nummer: null, meldung: 'Das ist eine Rechnung. Rechnungen darfst du nicht scannen.' })] })
        zeige(`/dokumente-scannen?scan=${id}`)
        const dialog = await screen.findByRole('dialog', { name: 'Nicht angenommen' })
        await userEvent.click(within(dialog).getByRole('button', { name: 'Verstanden' }))
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    })
    /** Mit echtem Browser-Verlauf: „Zurück“ kommt dort erst nach dem Neuzeichnen an. */
    function zeigeMitVerlauf(id: number) {
        const AndereSeite = () => {
            const navigate = useNavigate()
            return <button onClick={() => oeffneScan(navigate, id)}>Ansehen</button>
        }
        window.history.replaceState(null, '', '/projekte')
        render(
            <ToastProvider><ConfirmProvider><BrowserRouter>
                <Adresse />
                <Routes>
                    <Route path="/dokumente-scannen" element={<DokumenteScannenPage />} />
                    <Route path="*" element={<AndereSeite />} />
                </Routes>
            </BrowserRouter></ConfirmProvider></ToastProvider>,
        )
    }
    it.each([['auf der ersten Seite', 0], ['weiter hinten in der Liste', 25]])('lässt einen weggetippten Scan nicht wiederkommen (%s)', async (_wo, davor) => {
        const id = neu()
        const server = testServer({ scans: [
            ...Array.from({ length: davor }, (_, i) => scan({ id: 1000 - i, nummer: `Nr-${i}` })),
            scan({ id, stand: 'NICHT_ERLAUBT', art: 'RECHNUNG', artName: 'Rechnung', nummer: null, meldung: 'Das ist eine Rechnung.' }),
        ] })
        zeigeMitVerlauf(id)
        await userEvent.click(screen.getByRole('button', { name: 'Ansehen' }))
        await userEvent.click(within(await screen.findByRole('dialog', { name: 'Nicht angenommen' })).getByRole('button', { name: 'Verstanden' }))
        await waitFor(() => expect(screen.getByTestId('adresse')).toHaveTextContent(/^\/dokumente-scannen$/))
        await act(async () => { await new Promise(r => setTimeout(r, 100)) })
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
        expect(screen.queryByRole('button', { name: /Nicht angenommen/ })).not.toBeInTheDocument()
        expect(server.aufrufe.filter(a => a.art === 'GET' && a.pfad === `/api/scans/${id}`)).toHaveLength(davor ? 1 : 0)
        await act(async () => { window.history.back(); await new Promise(r => setTimeout(r, 50)) })
        expect(screen.getByTestId('adresse')).toHaveTextContent('/projekte')
    })
    it.each([
        ['ohne Netz', () => Promise.reject(new TypeError('Failed to fetch')), /^Keine Verbindung\. Bitte versuch es noch einmal/],
        ['wenn es ihn nicht mehr gibt', () => Promise.resolve(new Response('{}', { status: 404 })), 'Diesen Scan gibt es nicht mehr.'],
    ])('sagt %s Bescheid und zeigt die Liste', async (_fall, antwort, satz) => {
        const id = neu()
        testServer().sonder.set(`GET /api/scans/${id}`, antwort)
        zeigeMitVerlauf(id)
        await userEvent.click(screen.getByRole('button', { name: 'Ansehen' }))
        expect(await screen.findByText(satz)).toBeInTheDocument()
        await waitFor(() => expect(screen.getByTestId('adresse')).toHaveTextContent(/^\/dokumente-scannen$/))
    })
    it('holt einen Scan einzeln, der nicht auf der ersten Seite steht', async () => {
        const scans = Array.from({ length: 30 }, (_, i) => scan({ id: 30 - i, nummer: `Nr-${30 - i}` }))
        testServer({ scans })
        zeige('/dokumente-scannen?scan=2')
        expect(await screen.findByRole('dialog', { name: 'Lieferschein Nr-2' })).toBeInTheDocument()
    })
})

describe('Nach der Ablehnung freigeschaltet', () => {
    it('bietet „Jetzt annehmen“ als Hauptaktion und nimmt mit derselben Art an', async () => {
        const id = neu()
        const server = testServer({ rechte: rechte({ arten: [LIEFERSCHEIN, RECHNUNG] }), scans: [scan({
            id, stand: 'NICHT_ERLAUBT', art: 'RECHNUNG', artName: 'Rechnung', nummer: null, lieferantId: null, lieferantName: null, gelesenerLieferant: null,
            nachtraeglichErlaubt: true, version: 4, meldung: 'Das ist eine Rechnung. Du darfst sie jetzt scannen.',
        })] })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /Rechnung.*Jetzt erlaubt/ }))
        const dialog = await screen.findByRole('dialog', { name: 'Jetzt erlaubt' })
        expect(within(dialog).getByText('Das ist eine Rechnung. Du darfst sie jetzt scannen.')).toBeInTheDocument()
        await userEvent.click(within(dialog).getByRole('button', { name: 'Jetzt annehmen' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({
            art: 'PUT', pfad: `/api/scans/${id}`, body: { art: 'RECHNUNG', lieferantId: null, aufteilung: 'VOLLSTAENDIG', version: 4 },
        })))
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    })
})

describe('Berichtigen', () => {
    it('holt bei einem veralteten Eintrag den neuen Stand und zeigt die Meldung', async () => {
        const s = offen()
        const server = testServer({ scans: [s] })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /LS-5/ }))
        await userEvent.click(await screen.findByRole('radio', { name: 'Stahlhandel Muster GmbH' }))
        // Das Büro war schneller und hat andere Vorschläge und eine neue Fassung hinterlassen.
        server.scans = [{ ...s, version: 1, lieferantVorschlaege: [{ id: 3, name: 'Stahlhandel Muster GmbH' }, { id: 9, name: 'Schrauben Muster' }] }]
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
        expect(await screen.findByText(/Der Eintrag wurde inzwischen geändert/)).toBeInTheDocument()
        expect(await screen.findByRole('radio', { name: 'Schrauben Muster' })).toBeInTheDocument()
        expect(screen.getByRole('radio', { name: 'Stahlhandel Muster GmbH' })).not.toBeChecked()
        await userEvent.click(screen.getByRole('radio', { name: 'Schrauben Muster' }))
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
        await waitFor(() => expect(server.scans[0]).toMatchObject({ lieferantId: 9, version: 2 }))
    })

    it('behält „Nur Teile“ an einer Rechnung, wenn nur der Lieferant geändert wird', async () => {
        const s = offen({ art: 'RECHNUNG', artName: 'Rechnung', nummer: 'RE-1', aufteilung: 'TEILWEISE' })
        const server = testServer({ scans: [s], rechte: rechte({ arten: [LIEFERSCHEIN, RECHNUNG, BELEG], darfAufteilen: true }) })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /RE-1/ }))
        expect(await screen.findByRole('radio', { name: 'Nur Teile' })).toBeChecked()
        await userEvent.click(screen.getByRole('radio', { name: 'Stahlhandel Muster GmbH' }))
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({
            art: 'PUT', body: { art: 'RECHNUNG', lieferantId: 3, aufteilung: 'TEILWEISE', version: 0 },
        })))
    })

    it('schickt die Aufteilung unverändert mit, wenn die Auswahl nicht zu sehen ist', async () => {
        const s = offen({ art: 'RECHNUNG', artName: 'Rechnung', nummer: 'RE-2', aufteilung: 'TEILWEISE' })
        const server = testServer({ scans: [s], rechte: rechte({ arten: [LIEFERSCHEIN, RECHNUNG] }) })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /RE-2/ }))
        await userEvent.click(await screen.findByRole('radio', { name: 'Stahlhandel Muster GmbH' }))
        expect(screen.queryByRole('radio', { name: 'Nur Teile' })).not.toBeInTheDocument()
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({ art: 'PUT', body: expect.objectContaining({ aufteilung: 'TEILWEISE' }) })))
    })

    it('bietet ohne gelesene Positionen „Ganz für die Firma“ an', async () => {
        const id = neu()
        const server = testServer({ scans: [scan({ id, stand: 'POSITIONEN_OFFEN', positionenGelesen: false, art: 'BELEG', artName: 'Kassenbon oder Beleg', nummer: null, lieferantId: null, lieferantName: null, aufteilung: 'TEILWEISE' })], rechte: rechte({ arten: [BELEG], darfAufteilen: true }) })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /Keine Positionen gelesen/ }))
        const detail = await screen.findByRole('dialog', { name: /Kassenbon/ })
        expect(within(detail).getByText('Du kannst es auch dem Büro überlassen.')).toBeInTheDocument()
        expect(within(detail).queryByRole('button', { name: 'Positionen auswählen' })).not.toBeInTheDocument()
        await userEvent.click(within(detail).getByRole('button', { name: 'Ganz für die Firma' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({
            art: 'PUT', body: { art: 'BELEG', lieferantId: null, aufteilung: 'VOLLSTAENDIG', version: 0 },
        })))
    })

    const offen = (teil = {}) => scan({
        id: neu(), stand: 'LIEFERANT_OFFEN', art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-5', lieferantId: null, lieferantName: null,
        gelesenerLieferant: 'Stahlhandel Muster', lieferantVorschlaege: [{ id: 3, name: 'Stahlhandel Muster GmbH' }], ...teil,
    })

    it('ordnet den Lieferanten mit einem Vorschlag zu', async () => {
        const s = offen()
        const server = testServer({ scans: [s] })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /LS-5/ }))
        const detail = await screen.findByRole('dialog', { name: /LS-5/ })
        expect(within(detail).getByText('Gelesen: „Stahlhandel Muster“')).toBeInTheDocument()
        await userEvent.click(within(detail).getByRole('radio', { name: 'Stahlhandel Muster GmbH' }))
        await userEvent.click(within(detail).getByRole('button', { name: 'Speichern' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({
            art: 'PUT', body: { art: 'LIEFERSCHEIN', lieferantId: 3, aufteilung: 'VOLLSTAENDIG', version: 0 },
        })))
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
        expect(await screen.findByText('Liegt beim Lieferanten')).toBeInTheDocument()
    })

    it('behält die Eingaben bei einem Fehler und nennt den Grund vom Server', async () => {
        const s = offen()
        const server = testServer({ scans: [s] })
        server.sonder.set(`PUT /api/scans/${s.id}`, () => new Response(JSON.stringify({ message: 'Gerade gestört. Bitte versuch es noch einmal.' }), { status: 500 }))
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /LS-5/ }))
        await userEvent.click(await screen.findByRole('radio', { name: 'Stahlhandel Muster GmbH' }))
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
        expect(await screen.findByText('Gerade gestört. Bitte versuch es noch einmal.')).toBeInTheDocument()
        expect(screen.getByRole('radio', { name: 'Stahlhandel Muster GmbH' })).toBeChecked()
    })

    it.each([
        ['beim Lieferschein nie', LIEFERSCHEIN, true],
        ['bei der Rechnung nicht ohne Recht', RECHNUNG, false],
        ['beim Kassenbon nicht ohne Recht', BELEG, false],
    ])('bietet „Nur Teile“ %s an', async (_fall, art, darfAufteilen) => {
        testServer({ scans: [scan({ id: neu(), art: art.typ, artName: art.name, nummer: 'X-1' })], rechte: rechte({ arten: [LIEFERSCHEIN, RECHNUNG, BELEG], darfAufteilen }) })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /X-1/ }))
        expect(await screen.findByRole('combobox', { name: 'Was ist das?' })).toBeInTheDocument()
        expect(screen.queryByRole('radio', { name: /Nur Teile/ })).not.toBeInTheDocument()
    })

    it.each([['Kassenbon', BELEG], ['Rechnung', RECHNUNG]])('bietet „Nur Teile“ mit dem Recht dazu an: %s', async (_fall, art) => {
        const bon = scan({ id: neu(), stand: 'FERTIG', art: art.typ, artName: art.name, nummer: null, lieferantId: null, lieferantName: null })
        const server = testServer({ scans: [bon], rechte: rechte({ arten: [LIEFERSCHEIN, art], darfAufteilen: true }) })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: new RegExp(art.name) }))
        await userEvent.click(await screen.findByRole('radio', { name: /Nur Teile/ }))
        await userEvent.click(screen.getByRole('button', { name: 'Speichern' }))
        await waitFor(() => expect(server.aufrufe).toContainEqual(expect.objectContaining({ art: 'PUT', body: expect.objectContaining({ aufteilung: 'TEILWEISE' }) })))
    })

    it('zeigt vom Büro geprüfte Scans nur an', async () => {
        testServer({ scans: [offen({ stand: 'GEPRUEFT', aenderbar: false, lieferantId: 3, lieferantName: 'Stahlhandel Muster' })] })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /LS-5/ }))
        const detail = await screen.findByRole('dialog', { name: /LS-5/ })
        expect(within(detail).queryByRole('button', { name: 'Speichern' })).not.toBeInTheDocument()
        await act(async () => { within(detail).getByRole('button', { name: 'Schließen' }).click() })
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    })

    it('führt bei offenen Positionen zur Auswahl', async () => {
        const id = neu()
        testServer({ scans: [scan({ id, stand: 'POSITIONEN_OFFEN', art: 'BELEG', artName: 'Kassenbon oder Beleg', aufteilung: 'TEILWEISE' })], rechte: rechte({ arten: [BELEG], darfAufteilen: true }) })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /Kassenbon/ }))
        await userEvent.click(await screen.findByRole('button', { name: 'Positionen auswählen' }))
        expect(screen.getByTestId('adresse')).toHaveTextContent(`/belege/${id}/positionen`)
    })
})

describe('Ware kontrollieren', () => {
    it('führt aus der Liste und aus dem offenen Scan zur Lieferung', async () => {
        testServer({ scans: [scan({ id: 1, nummer: 'LS-1', lieferungId: 77 }), scan({ id: 2, nummer: 'LS-2' })] })
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: /Lieferschein LS-1/ }))
        const offen = await screen.findByRole('dialog', { name: 'Lieferschein LS-1' })
        expect(within(offen).getByRole('button', { name: 'Ware kontrollieren' })).toBeInTheDocument()
        await userEvent.click(within(offen).getByRole('button', { name: 'Schließen' }))
        // Der Scan ohne offene Lieferung bekommt keinen Knopf.
        await userEvent.click(await screen.findByRole('button', { name: 'Ware kontrollieren' }))
        expect(screen.getByText('/wareneingang/77')).toBeInTheDocument()
    })
    it('wartet, solange das Programm noch liest', async () => {
        testServer({ scans: [scan({ id: neu(), stand: 'WIRD_GELESEN', lieferungId: 77 })] })
        zeige()
        await screen.findByText('Gespeichert, wird gelesen …')
        expect(screen.queryByRole('button', { name: 'Ware kontrollieren' })).not.toBeInTheDocument()
    })
})
