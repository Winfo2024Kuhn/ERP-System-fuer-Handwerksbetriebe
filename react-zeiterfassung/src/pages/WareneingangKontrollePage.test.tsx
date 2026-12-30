import 'fake-indexeddb/auto'
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ConfirmProvider } from '../components/ui/confirm-dialog'
import { ToastProvider } from '../components/ui/toast'
import { beendeFotoUebertragung, entwurfsFotos } from '../features/wareneingang/fotoWarteschlange'
import { detail, kontrolle, position } from '../features/wareneingang/testdaten'
import { json, konflikt, testServer } from '../features/wareneingang/wareneingangTestServer'
import WareneingangKontrollePage from './WareneingangKontrollePage'

let id = 900
beforeEach(() => {
    localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: ++id, name: 'Max Mustermann' }))
    // Kennt jsdom nicht, braucht das Sheet (vaul) aber.
    Element.prototype.setPointerCapture ??= () => {}
    Element.prototype.scrollIntoView ??= () => {}
    URL.createObjectURL ??= () => 'blob:test'
    URL.revokeObjectURL ??= () => {}
})
afterEach(() => { cleanup(); beendeFotoUebertragung(); vi.unstubAllGlobals(); localStorage.clear() })

const Ort = () => <output data-testid="ort">{useLocation().pathname}</output>
const zeige = () => render(
    <ToastProvider><ConfirmProvider><MemoryRouter initialEntries={['/wareneingang/55']}>
        <Routes><Route path="/wareneingang/:id" element={<WareneingangKontrollePage />} /><Route path="*" element={null} /></Routes><Ort />
    </MemoryRouter></ConfirmProvider></ToastProvider>,
)
const KONTROLLE = 'POST /api/wareneingang/lieferungen/55/kontrolle'
const oeffne = async (name: RegExp) => {
    await userEvent.click(await screen.findByRole('button', { name }))
    return screen.findByRole('dialog')
}
const uebernimm = (sheet: HTMLElement) => userEvent.click(within(sheet).getByRole('button', { name: 'Übernehmen' }))
const zu = () => waitFor(() => expect(screen.queryByRole('button', { name: 'Übernehmen' })).not.toBeInTheDocument())

describe('Alles passt', () => {
    it('zeigt je Position die drei Mengen und speichert mit einem Tipp', async () => {
        const server = testServer()
        zeige()
        const karte = await screen.findByRole('button', { name: /Rundrohr/ })
        expect(karte).toHaveTextContent(/Bestellt4 StkLaut Lieferschein4 StkAngekommen4 Stk/)
        expect(screen.getByText(/Verglichen mit Bestellung AB-900/)).toBeInTheDocument()
        expect(screen.getByText(/Menge, Abmessung und Werkstoff stimmen, keine sichtbaren Schäden/)).toBeInTheDocument()
        await userEvent.click(screen.getByRole('button', { name: 'Alles passt laut Bestellung' }))
        expect(await screen.findByRole('heading', { name: 'Alles passt' })).toBeInTheDocument()
        expect(screen.getByText(/Max Mustermann am 30.12.2026, 08:12 Uhr/)).toBeInTheDocument()
        expect(server.kontrollen).toEqual([{ vorgangId: expect.stringMatching(/^[0-9a-f-]{36}$/), stand: 'S1', positionen: [] }])
    })
    it('nennt ohne Bestellung nur den Lieferschein', async () => {
        testServer({ details: [detail({ bestellung: null, positionen: [position({ bestellt: null, bestelltEinheit: null })] })] })
        zeige()
        expect(await screen.findByRole('button', { name: 'Alles passt laut Lieferschein' })).toBeInTheDocument()
        expect(screen.getByText(/Keine Bestellung dazu gefunden/)).toBeInTheDocument()
    })
})

describe('Abweichungen', () => {
    it('stehen oben, „noch offen“ nicht', async () => {
        testServer({ details: [detail({ positionen: [position({ schluessel: 'B3', bezeichnung: 'Winkel', lautLieferschein: null, hinweis: 'FEHLT_AUF_LIEFERSCHEIN' }), position({ hinweis: 'NOCH_OFFEN', schonGeliefert: 2 })] })] })
        zeige()
        const oben = await screen.findByRole('region', { name: 'Bitte genau ansehen' })
        expect(within(oben).getByRole('button', { name: /Winkel.*Steht nicht auf dem Lieferschein/ })).toBeInTheDocument()
        const rest = screen.getByRole('region', { name: 'Weitere Positionen' })
        expect(within(rest).getByRole('button', { name: /Rundrohr.*Rest kommt noch/ })).toHaveTextContent('Früher schon geliefert: 2 Stk')
    })
})

describe('Mangel', () => {
    it('beschädigt mit Foto und Bemerkung wird zur Reklamation', async () => {
        const server = testServer()
        zeige()
        const sheet = await oeffne(/Rundrohr/)
        await userEvent.click(within(sheet).getByRole('radio', { name: 'Beschädigt' }))
        fireEvent.change(within(sheet).getByLabelText('Foto aufnehmen', { selector: 'input' }), { target: { files: [new File(['b'], 'rohr.jpg', { type: 'image/jpeg' })] } })
        expect(await within(sheet).findByRole('img', { name: 'Foto 1' })).toBeInTheDocument()
        await userEvent.type(within(sheet).getByRole('textbox', { name: 'Bemerkung' }), '1 Rohr verbogen')
        await uebernimm(sheet)
        await zu()
        expect(screen.getByRole('button', { name: /Rundrohr/ })).toHaveTextContent(/Beschädigt.*1 Rohr verbogen.*1 Foto/)

        await userEvent.click(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
        expect(await screen.findByRole('heading', { name: 'Mangel gemeldet' })).toBeInTheDocument()
        expect(server.kontrollen[0].positionen).toEqual([expect.objectContaining({ schluessel: 'L1', angekommen: 4, mangel: 'BESCHAEDIGT', bemerkung: '1 Rohr verbogen' })])
        await waitFor(() => expect(server.fotos).toEqual([expect.objectContaining({ kontrolleId: 9, positionId: '500' })]))
        await userEvent.click(screen.getByRole('button', { name: 'Reklamation ansehen' }))
        expect(screen.getByTestId('ort')).toHaveTextContent('/reklamationen/12')
    })
    it('prüft die Menge im Sheet und sagt, was fehlt', async () => {
        testServer()
        zeige()
        const sheet = await oeffne(/Rundrohr/)
        await userEvent.click(within(sheet).getByRole('radio', { name: 'Menge falsch' }))
        await uebernimm(sheet)
        expect(within(sheet).getByRole('alert')).toHaveTextContent('Trag ein, wie viel wirklich angekommen ist.')
        const menge = within(sheet).getByRole('textbox', { name: /Angekommen/ })
        await userEvent.clear(menge)
        await userEvent.type(menge, '3')
        await uebernimm(sheet)
        await zu()
        expect(screen.getByRole('button', { name: /Rundrohr/ })).toHaveTextContent(/Angekommen3 Stk/)
        expect(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' })).toBeEnabled()
    })
    it('lässt sich wieder zurücknehmen, abgebrochene Fotos sind weg', async () => {
        testServer()
        zeige()
        const sheet = await oeffne(/Rundrohr/)
        await userEvent.click(within(sheet).getByRole('radio', { name: 'Falsche Ware' }))
        fireEvent.change(within(sheet).getByLabelText('Foto aufnehmen', { selector: 'input' }), { target: { files: [new File(['b'], 'x.jpg', { type: 'image/jpeg' })] } })
        await within(sheet).findByRole('img', { name: 'Foto 1' })
        await userEvent.click(within(sheet).getByRole('button', { name: 'Abbrechen' }))
        await waitFor(async () => expect(await entwurfsFotos(55)).toEqual([]))
        expect(screen.getByRole('button', { name: 'Alles passt laut Bestellung' })).toBeInTheDocument()
    })
    it('berichtigt falsch Gelesenes, ohne daraus einen Mangel zu machen', async () => {
        const server = testServer({ details: [detail({ positionen: [position({ bezeichnung: 'Rundr0hr', lautLieferschein: 41 })] })] })
        zeige()
        const sheet = await oeffne(/Rundr0hr/)
        await userEvent.click(within(sheet).getByRole('button', { name: 'Falsch gelesen? Berichtigen' }))
        const name = within(sheet).getByRole('textbox', { name: 'Bezeichnung' })
        await userEvent.clear(name)
        await userEvent.type(name, 'Rundrohr')
        const menge = within(sheet).getByRole('textbox', { name: /Menge laut Lieferschein/ })
        await userEvent.clear(menge)
        await userEvent.type(menge, '4')
        await uebernimm(sheet)
        await zu()
        await userEvent.click(screen.getByRole('button', { name: 'Alles passt laut Bestellung' }))
        await waitFor(() => expect(server.kontrollen[0]?.positionen).toEqual([{ schluessel: 'L1', bezeichnung: 'Rundrohr', einheit: null, lautLieferschein: 4, angekommen: 4, mangel: null, bemerkung: null }]))
    })
})

describe('Nichts gelesen', () => {
    it('sagt es klar, bietet Ergänzen an und behauptet nicht, alles passe', async () => {
        const server = testServer({ details: [detail({ bestellung: null, positionen: [] })] })
        zeige()
        expect(await screen.findByText('Auf dem Lieferschein waren keine Positionen zu lesen.')).toBeInTheDocument()
        expect(screen.queryByRole('button', { name: /Alles passt/ })).not.toBeInTheDocument()
        expect(screen.getByRole('button', { name: 'Ohne Kontrolle zurück' })).toBeInTheDocument()

        const sheet = await oeffne(/Position hinzufügen/)
        await userEvent.type(within(sheet).getByRole('textbox', { name: 'Bezeichnung' }), 'Rohr')
        await userEvent.type(within(sheet).getByRole('textbox', { name: /Angekommen/ }), '4')
        await uebernimm(sheet)
        await zu()
        await userEvent.click(screen.getByRole('button', { name: 'Alles passt laut Lieferschein' }))
        await waitFor(() => expect(server.kontrollen[0]?.positionen).toEqual([{ schluessel: null, bezeichnung: 'Rohr', einheit: 'Stk', lautLieferschein: null, angekommen: 4, mangel: null, bemerkung: null }]))
    })
})

describe('Wenn etwas dazwischenkommt', () => {
    it('ohne Netz bleiben die Eingaben, auch nach dem Schließen der App', async () => {
        const server = testServer()
        zeige()
        const sheet = await oeffne(/Rundrohr/)
        await userEvent.click(within(sheet).getByRole('radio', { name: 'Beschädigt' }))
        await uebernimm(sheet)
        await zu()
        server.netz = false
        await userEvent.click(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
        expect(await screen.findByText(/Deine Eingaben sind auf dem Handy gespeichert/)).toBeInTheDocument()
        cleanup()
        server.netz = true
        zeige()
        await userEvent.click(await screen.findByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
        expect(await screen.findByRole('heading', { name: 'Mangel gemeldet' })).toBeInTheDocument()
        expect(server.kontrollen).toHaveLength(1)
    })
    it('409: zeigt den Satz und danach, wer kontrolliert hat', async () => {
        const server = testServer()
        zeige()
        const knopf = await screen.findByRole('button', { name: 'Alles passt laut Bestellung' })
        server.sonder.set(KONTROLLE, () => {
            server.details[0].kontrolle = kontrolle({ von: 'Erika Mustermann' })
            return konflikt('SCHON_KONTROLLIERT')
        })
        await userEvent.click(knopf)
        expect(await screen.findByText('Diese Lieferung wurde schon kontrolliert.')).toBeInTheDocument()
        expect(await screen.findByText(/Erika Mustermann am/)).toBeInTheDocument()
        expect(screen.queryByRole('button', { name: /Alles passt/ })).not.toBeInTheDocument()
    })
    it('409 „neu gelesen“: der Mangel hängt danach an der neuen Position', async () => {
        const server = testServer()
        zeige()
        const sheet = await oeffne(/Rundrohr/)
        await userEvent.click(within(sheet).getByRole('radio', { name: 'Beschädigt' }))
        await uebernimm(sheet)
        await zu()
        server.sonder.set(KONTROLLE, () => {
            Object.assign(server.details[0], { stand: 'S2', positionen: [position({ schluessel: 'L99' })] })
            server.sonder.clear()
            return konflikt('NEU_GELESEN')
        })
        await userEvent.click(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
        expect(await screen.findByText(/inzwischen neu gelesen/)).toBeInTheDocument()
        await waitFor(() => expect(screen.queryByText(/Flachstahl/)).not.toBeInTheDocument())
        await userEvent.click(await screen.findByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
        await waitFor(() => expect(server.kontrollen[0]?.positionen[0]).toMatchObject({ schluessel: 'L99', mangel: 'BESCHAEDIGT' }))
    })
    it('unbekannte Lieferung: Satz vom Server und Weg zurück', async () => {
        testServer({ details: [] })
        zeige()
        expect(await screen.findByText('Diese Lieferung gibt es nicht.')).toBeInTheDocument()
    })
})

it('zeigt eine schon kontrollierte Lieferung nur noch als Ergebnis', async () => {
    testServer({ details: [detail({ kontrolle: kontrolle({ ergebnis: 'MANGEL', von: 'Erika Mustermann' }) })] })
    zeige()
    expect(await screen.findByRole('heading', { name: 'Mangel gemeldet' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reklamation ansehen' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Position hinzufügen/ })).not.toBeInTheDocument()
})

describe('Positionen werden noch gelesen', () => {
    it('sagt es, sperrt „Alles passt“ und zeigt sie von selbst, sobald sie da sind', async () => {
        vi.useFakeTimers({ shouldAdvanceTime: true })
        try {
            const server = testServer({ details: [detail({ positionen: [], positionenWerdenGelesen: true })] })
            zeige()
            expect(await screen.findByText('Die Positionen werden noch gelesen.')).toBeInTheDocument()
            expect(screen.queryByText(/keine Positionen zu lesen/)).not.toBeInTheDocument()
            expect(screen.getByRole('button', { name: 'Alles passt laut Bestellung' })).toBeDisabled()
            expect(screen.getByText(/Du kannst die Ware annehmen, sobald/)).toBeInTheDocument()
            server.details = [detail()]
            await vi.advanceTimersByTimeAsync(6_000)
            expect(await screen.findByRole('button', { name: /Rundrohr/ })).toBeInTheDocument()
            expect(screen.getByRole('button', { name: 'Alles passt laut Bestellung' })).toBeEnabled()
        } finally { vi.useRealTimers() }
    })
    it('hört nach einer Weile auf nachzufragen, „Neu laden“ geht weiter', async () => {
        vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
        /** Je Schritt fünf Sekunden, dazwischen läuft der Handy-Speicher in echter Zeit. */
        const warte = async (schritte: number) => {
            for (let i = 0; i < schritte; i++) {
                await vi.advanceTimersByTimeAsync(5_000)
                for (let t = 0; t < 12; t++) await act(() => new Promise<void>(weiter => { setImmediate(weiter) }))
            }
        }
        try {
            const server = testServer({ details: [detail({ positionen: [], positionenWerdenGelesen: true })] })
            zeige()
            await warte(45)
            const bisher = server.aufrufe.length
            await warte(20)
            expect(server.aufrufe).toHaveLength(bisher)
            expect(bisher).toBe(31)
            expect(screen.getByText(/dauert länger als sonst/)).toBeInTheDocument()
            server.details = [detail()]
            fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }))
            await warte(1)
            expect(screen.getByRole('button', { name: /Rundrohr/ })).toBeInTheDocument()
        } finally { vi.useRealTimers() }
    })
    it('„Neu laden“ gibt es auch, wenn nichts zu lesen war, und ein Fehler wird gemeldet', async () => {
        const server = testServer({ details: [detail({ positionen: [] })] })
        zeige()
        const knopf = await screen.findByRole('button', { name: 'Neu laden' })
        server.netz = false
        await userEvent.click(knopf)
        expect(await screen.findByText(/Keine Verbindung/)).toBeInTheDocument()
        server.netz = true
        server.details = [detail()]
        await userEvent.click(screen.getByRole('button', { name: 'Neu laden' }))
        expect(await screen.findByRole('button', { name: /Rundrohr/ })).toBeInTheDocument()
    })
})

it('sperrt während des Sendens Positionen, Ergänzen und Fotos', async () => {
    const server = testServer()
    zeige()
    const knopf = await screen.findByRole('button', { name: 'Alles passt laut Bestellung' })
    let weiter = () => {}
    server.sonder.set(KONTROLLE, () => new Promise(fertig => { weiter = () => fertig(json({}, 503)) }))
    await userEvent.click(knopf)
    for (const name of [/Rundrohr/, 'Position hinzufügen', 'Foto aufnehmen', 'Aus Galerie wählen']) expect(screen.getByRole('button', { name })).toBeDisabled()
    await waitFor(() => expect(server.aufrufe).toContain(KONTROLLE))
    weiter()
    await waitFor(() => expect(screen.getByRole('button', { name: /Rundrohr/ })).toBeEnabled())
})

it('sagt es, wenn ein Foto nach dem Neulesen zur ganzen Lieferung rutscht', async () => {
    const server = testServer()
    zeige()
    const sheet = await oeffne(/Rundrohr/)
    await userEvent.click(within(sheet).getByRole('radio', { name: 'Beschädigt' }))
    fireEvent.change(within(sheet).getByLabelText('Foto aufnehmen', { selector: 'input' }), { target: { files: [new File(['b'], 'x.jpg', { type: 'image/jpeg' })] } })
    await within(sheet).findByRole('img', { name: 'Foto 1' })
    await uebernimm(sheet)
    await zu()
    server.details = [detail({ stand: 'S2', positionen: [position({ schluessel: 'L99', bezeichnung: 'Ganz anders gelesen' })] })]
    await userEvent.click(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
    expect(await screen.findByText(/1 Foto gehört jetzt zur ganzen Lieferung/)).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Fotos zur ganzen Lieferung' })).getByRole('img', { name: 'Foto 1' })).toBeInTheDocument()
})

it('behält Eingaben und Fotos, solange unklar ist, ob die eigene Kontrolle gespeichert ist', async () => {
    const server = testServer()
    zeige()
    const sheet = await oeffne(/Rundrohr/)
    await userEvent.click(within(sheet).getByRole('radio', { name: 'Beschädigt' }))
    fireEvent.change(within(sheet).getByLabelText('Foto aufnehmen', { selector: 'input' }), { target: { files: [new File(['b'], 'x.jpg', { type: 'image/jpeg' })] } })
    await within(sheet).findByRole('img', { name: 'Foto 1' })
    await uebernimm(sheet)
    await zu()
    server.antwortVerloren = true
    await userEvent.click(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
    await screen.findByText(/Deine Eingaben sind auf dem Handy gespeichert/)
    const { vorgangId } = server.kontrollen[0]
    server.sonder.set(KONTROLLE, () => konflikt('SCHON_KONTROLLIERT'))
    server.sonder.set(`GET /api/wareneingang/kontrollen/vorgang/${vorgangId}`, () => json({}, 503))
    await userEvent.click(screen.getByRole('button', { name: 'Ware annehmen (1 Mangel)' }))
    expect(await screen.findByRole('heading', { name: 'Mangel gemeldet' })).toBeInTheDocument()
    expect(await entwurfsFotos(55)).toHaveLength(1)
})
