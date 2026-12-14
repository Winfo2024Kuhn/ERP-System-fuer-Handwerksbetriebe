import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { ToastProvider } from '../components/ui/toast'
import { terminAusEintrag, terminAusGeburtstag } from '../features/kalender/kalenderDaten'
import type { KalenderEintrag, KalenderTermin } from '../features/kalender/typen'
import TerminDetailPage from './TerminDetailPage'

/** Detail für Website-Anfrage (Antwortfrist) und Geburtstag. Nur Dummy-Daten. */

const frist = (teil: Partial<KalenderEintrag> = {}): KalenderTermin => terminAusEintrag({
    id: 5, titel: 'Antwort an Max Mustermann', beschreibung: null, datum: '2026-12-17', startZeit: null, endeZeit: null,
    ganztaegig: true, farbe: null, projektId: null, projektName: null, kundeId: null, kundeName: null, lieferantId: null,
    lieferantName: null, anfrageId: 42, anfrageBetreff: 'Geländer Mustermann', erstellerId: null, erstellerName: null,
    teilnehmer: [], art: 'ANFRAGE_FRIST', erledigtAm: null, ...teil,
})

function Adresse() {
    const ort = useLocation()
    return <span data-testid="adresse">{ort.pathname}{ort.search}</span>
}

function zeige(termin: KalenderTermin) {
    render(
        <ToastProvider>
            <MemoryRouter initialEntries={[{ pathname: `/kalender/termin/${termin.datum}/${termin.key}`, state: { termin } }]}>
                <Routes>
                    <Route path="/kalender/termin/:datum/:key" element={<TerminDetailPage token="geheim" />} />
                    <Route path="*" element={<Adresse />} />
                </Routes>
            </MemoryRouter>
        </ToastProvider>,
    )
}

describe('TerminDetailPage – Website-Anfrage', () => {
    it('zeigt „Noch offen“, Kunde, Bauvorhaben, Eingang und öffnet die Anfrage', async () => {
        const user = userEvent.setup()
        zeige(frist({ kundeName: 'Max Mustermann', anfrageEingangAm: '2026-12-14' }))
        expect(screen.getByRole('heading', { level: 1, name: 'Website-Anfrage' })).toBeInTheDocument()
        expect(screen.getByText('Kunde')).toBeInTheDocument()
        expect(screen.getByText('Bauvorhaben')).toBeInTheDocument()
        expect(screen.getByText('Eingegangen am')).toBeInTheDocument()
        expect(screen.getByText('14.12.2026')).toBeInTheDocument()
        expect(screen.getByText('Noch offen')).toBeInTheDocument()
        // Die Anfrage steht nur einmal da, nicht zusätzlich unter „Verknüpft mit“.
        expect(screen.queryByText('Verknüpft mit')).not.toBeInTheDocument()
        await user.click(screen.getByRole('button', { name: /Anfrage öffnen/ }))
        expect(screen.getByTestId('adresse')).toHaveTextContent('/anfragen?id=42')
    })

    it('zeigt, wann die Anfrage erledigt wurde', () => {
        zeige(frist({ erledigtAm: '2026-12-15T10:12:00' }))
        expect(screen.getByText('Erledigt am 15.12.2026')).toBeInTheDocument()
    })

    it('zeigt ohne Anfrage (ins Projekt übernommen) keinen Link', () => {
        zeige(frist({ anfrageId: null, erledigtAm: '2026-12-15T10:12:00' }))
        expect(screen.getByText('Geländer Mustermann')).toBeInTheDocument()
        expect(screen.queryByRole('button', { name: /Anfrage öffnen/ })).not.toBeInTheDocument()
    })
})

describe('TerminDetailPage – Geburtstag', () => {
    it('zeigt Name und Firma, aber kein Alter', () => {
        zeige(terminAusGeburtstag({
            datum: '2026-12-17', art: 'KUNDE', name: 'Max Mustermann', firma: 'Muster GmbH', mitarbeiterId: null, kundeId: 7, lieferantId: null,
        }))
        expect(screen.getByRole('heading', { name: 'Geburtstag Max Mustermann' })).toBeInTheDocument()
        expect(screen.getByRole('heading', { level: 1, name: 'Geburtstag' })).toBeInTheDocument()
        expect(screen.getByText('Name')).toBeInTheDocument()
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument()
        expect(screen.getByText('Firma')).toBeInTheDocument()
        expect(screen.getByText('Muster GmbH')).toBeInTheDocument()
        expect(screen.queryByText(/Jahre/)).not.toBeInTheDocument()
    })
})
