import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { openExternalMap } from '../../lib/karte'
import { LieferantDetail } from './LieferantDetail'
import type { Lieferant } from './lieferant'

vi.mock('../../lib/karte', async original => ({
    ...(await original<typeof import('../../lib/karte')>()),
    openExternalMap: vi.fn(),
}))

const voll: Lieferant = {
    id: 32,
    lieferantenname: 'Musterbau Beschläge GmbH',
    strasse: 'Musterstraße 1',
    plz: '97070',
    ort: 'Würzburg',
    telefon: '0931 123456',
    mobiltelefon: '0171 7654321',
}

function zeige(lieferant: Lieferant) {
    return render(
        <MemoryRouter initialEntries={['/lieferanten?id=32']}>
            <Routes>
                <Route path="/lieferanten" element={<LieferantDetail lieferant={lieferant} />} />
                <Route path="/lieferanten/:id/lieferscheine" element={<p>Lieferscheine-Seite</p>} />
                <Route path="/lieferanten/:id/reklamationen" element={<p>Reklamationen-Seite</p>} />
            </Routes>
        </MemoryRouter>,
    )
}

describe('LieferantDetail', () => {
    afterEach(() => vi.clearAllMocks())

    it('öffnet Karte und Navigation mit der Adresse', () => {
        zeige(voll)
        expect(screen.getByText('Musterstraße 1')).toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: 'Karte' }))
        expect(openExternalMap).toHaveBeenLastCalledWith('Musterstraße 1 97070 Würzburg', false)
        fireEvent.click(screen.getByRole('button', { name: 'Navigation' }))
        expect(openExternalMap).toHaveBeenLastCalledWith('Musterstraße 1 97070 Würzburg', true)
    })

    it('ohne Adresse zeigt einen Hinweis und gibt keine Adresse weiter', () => {
        zeige({ id: 32, lieferantenname: 'Musterbau Beschläge GmbH' })
        expect(screen.getByText('Keine Adresse hinterlegt')).toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: 'Karte' }))
        // Eine leere Adresse öffnet keine Karte (geprüft in lib/karte.test.ts).
        expect(openExternalMap).toHaveBeenCalledWith('', false)
    })

    it('führt zu den Lieferscheinen', () => {
        zeige(voll)
        fireEvent.click(screen.getByRole('button', { name: /Lieferscheine/ }))
        expect(screen.getByText('Lieferscheine-Seite')).toBeInTheDocument()
    })

    it('führt zur Reklamation', () => {
        zeige(voll)
        fireEvent.click(screen.getByRole('button', { name: /Reklamation/ }))
        expect(screen.getByText('Reklamationen-Seite')).toBeInTheDocument()
    })

    it('mit zwei Nummern öffnet „Anrufen“ die Nummernauswahl', async () => {
        zeige(voll)
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: /2 Nummern verfügbar/ }))
        const sheet = await screen.findByRole('dialog', { name: 'Nummer wählen' })
        expect(sheet).toHaveTextContent('0931 123456')
        expect(sheet).toHaveTextContent('0171 7654321')
    })

    it('mit einer Nummer ruft der Knopf direkt an', () => {
        zeige({ ...voll, telefon: '0931 ' })
        expect(screen.getByRole('link', { name: /Mobil.*0171 7654321.*Anrufen/ })).toHaveAttribute('href', 'tel:0171 7654321')
    })

    it('ohne Nummer steht ein Hinweis', () => {
        zeige({ ...voll, telefon: undefined, mobiltelefon: undefined })
        expect(screen.getByText('Keine Telefonnummer hinterlegt')).toBeInTheDocument()
    })
})
