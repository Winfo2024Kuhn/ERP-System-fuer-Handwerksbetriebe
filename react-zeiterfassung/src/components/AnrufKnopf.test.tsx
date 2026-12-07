import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { AnrufKnopf } from './AnrufKnopf'

describe('AnrufKnopf', () => {
    it('ruft eine einzelne Nummer direkt an', () => {
        render(<AnrufKnopf festnetz="0931 " mobil="0171 7654321" />)
        const link = screen.getByRole('link', { name: /Mobil.*0171 7654321.*Anrufen/ })
        expect(link).toHaveAttribute('href', 'tel:0171 7654321')
        expect(screen.queryByRole('button')).not.toBeInTheDocument()
    })

    it('zeigt Festnetz als „Telefon“', () => {
        render(<AnrufKnopf festnetz="0931 123456" />)
        expect(screen.getByRole('link', { name: /Telefon.*0931 123456/ })).toHaveAttribute('href', 'tel:0931 123456')
    })

    it('öffnet bei zwei Nummern die Nummernauswahl', async () => {
        render(<AnrufKnopf festnetz="0931 123456" mobil="0171 7654321" />)
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: /2 Nummern verfügbar/ }))
        const sheet = await screen.findByRole('dialog', { name: 'Nummer wählen' })
        expect(sheet).toHaveTextContent('0931 123456')
        expect(sheet).toHaveTextContent('0171 7654321')
    })

    it('ohne wählbare Nummer steht ein Hinweis', () => {
        render(<AnrufKnopf festnetz="0931 " mobil={null} />)
        expect(screen.getByText('Keine Telefonnummer hinterlegt')).toBeInTheDocument()
        expect(screen.queryByRole('link')).not.toBeInTheDocument()
    })
})
