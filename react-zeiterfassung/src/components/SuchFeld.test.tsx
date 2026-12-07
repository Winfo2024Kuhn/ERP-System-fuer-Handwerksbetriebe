import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { SuchFeld } from './SuchFeld'

describe('SuchFeld', () => {
    it('meldet jede Eingabe und ist über seine Beschriftung erreichbar', () => {
        const aendern = vi.fn()
        render(<SuchFeld wert="" onAendern={aendern} platzhalter="Projekt suchen..." label="Projekt suchen" />)
        const feld = screen.getByRole('textbox', { name: 'Projekt suchen' })
        expect(feld).toHaveAttribute('placeholder', 'Projekt suchen...')
        fireEvent.change(feld, { target: { value: 'Muster' } })
        expect(aendern).toHaveBeenCalledWith('Muster')
    })
})
