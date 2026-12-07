import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ProjekteListe } from './ProjekteListe'

const projekte = [
    { id: 1, name: 'Musterhaus', projektNummer: 'P-2026-001', kundenName: 'Max Mustermann', kundenOrt: 'Würzburg', projektArt: 'PAUSCHAL' as const },
    { id: 2, name: 'Hoftor', projektNummer: 'P-2026-002', kundenName: 'Erika Musterfrau' },
]

describe('ProjekteListe', () => {
    it('zeigt Name, Projektart, Kunde, Ort und Nummer; ein Tipp wählt das Projekt', () => {
        const waehle = vi.fn()
        render(<ProjekteListe projekte={projekte} onWaehle={waehle} />)
        expect(screen.getByText('Musterhaus')).toBeInTheDocument()
        expect(screen.getByText('Pauschal')).toHaveClass('bg-rose-50')
        expect(screen.getByText('Würzburg')).toBeInTheDocument()
        expect(screen.getByText('P-2026-002')).toBeInTheDocument()
        expect(screen.getAllByText(/Pauschal|Regie|Intern|Garantie/)).toHaveLength(1)
        fireEvent.click(screen.getByRole('button', { name: /Hoftor/ }))
        expect(waehle).toHaveBeenCalledWith(2)
    })

    it('ohne Projekte steht ein Hinweis', () => {
        render(<ProjekteListe projekte={[]} onWaehle={() => {}} />)
        expect(screen.getByText('Keine Projekte gefunden')).toBeInTheDocument()
    })
})
