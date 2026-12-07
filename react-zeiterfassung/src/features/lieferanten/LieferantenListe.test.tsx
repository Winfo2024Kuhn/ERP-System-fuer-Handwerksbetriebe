import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { LieferantenListe } from './LieferantenListe'
import type { Lieferant } from './lieferant'

const lieferanten: Lieferant[] = [
    { id: 31, lieferantenname: 'Muster Stahlhandel', ort: 'Würzburg', telefon: '0931 ', mobiltelefon: '0171 1234567' },
    { id: 32, lieferantenname: 'Musterbau Beschläge GmbH', aliasName: 'Beschlag-Muster' },
]

describe('LieferantenListe', () => {
    it('zeigt Name, zweiten Namen, Ort und die wählbare Nummer', () => {
        render(<LieferantenListe lieferanten={lieferanten} onWaehle={() => {}} />)
        const stahl = screen.getByRole('button', { name: /Muster Stahlhandel/ })
        expect(stahl).toHaveTextContent('Würzburg')
        // Reine Vorwahl im Festnetz zählt nicht, dann das Handy.
        expect(stahl).toHaveTextContent('0171 1234567')
        expect(screen.getByRole('button', { name: /Musterbau Beschläge GmbH/ })).toHaveTextContent('auch: Beschlag-Muster')
    })

    it('meldet den angetippten Lieferanten', () => {
        const onWaehle = vi.fn()
        render(<LieferantenListe lieferanten={lieferanten} onWaehle={onWaehle} />)
        fireEvent.click(screen.getByRole('button', { name: /Musterbau Beschläge GmbH/ }))
        expect(onWaehle).toHaveBeenCalledWith(32)
    })

    it('zeigt einen Hinweis, wenn nichts gefunden wurde', () => {
        render(<LieferantenListe lieferanten={[]} onWaehle={() => {}} />)
        expect(screen.getByText('Keine Lieferanten gefunden')).toBeInTheDocument()
    })
})
