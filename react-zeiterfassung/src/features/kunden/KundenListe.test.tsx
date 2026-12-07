import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { KundenListe } from './KundenListe'

describe('KundenListe', () => {
    it('zeigt Name, Ort und die erste anrufbare Nummer; ein Tipp wählt den Kunden', () => {
        const waehle = vi.fn()
        render(<KundenListe kunden={[
            { id: 1, name: 'Max Mustermann', ort: 'Würzburg', telefon: '0931 ', mobiltelefon: '0171 9988776' },
            { id: 2, name: 'Erika Musterfrau' },
        ]} onWaehle={waehle} />)
        expect(screen.getByText('Würzburg')).toBeInTheDocument()
        expect(screen.getByText('0171 9988776')).toBeInTheDocument()
        expect(screen.queryByText(/^0931\s*$/)).not.toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: /Erika Musterfrau/ }))
        expect(waehle).toHaveBeenCalledWith(2)
    })

    it('ohne Kunden steht ein Hinweis', () => {
        render(<KundenListe kunden={[]} onWaehle={() => {}} />)
        expect(screen.getByText('Keine Kunden gefunden')).toBeInTheDocument()
    })
})
