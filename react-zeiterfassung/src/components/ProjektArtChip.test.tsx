import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { ProjektArtChip } from './ProjektArtChip'

describe('ProjektArtChip', () => {
    it('zeigt Text und Farbe der Projektart', () => {
        render(<ProjektArtChip art="PAUSCHAL" />)
        const chip = screen.getByText('Pauschal')
        expect(chip).toHaveClass('bg-rose-50', 'text-rose-700', 'rounded')
    })

    it('runde Form für die Projektauswahl der Zeiterfassung', () => {
        render(<ProjektArtChip art="REGIE" anzeigeName="Regiearbeit" form="rund" />)
        expect(screen.getByText('Regiearbeit')).toHaveClass('rounded-full', 'bg-slate-200')
    })

    it('zeigt ohne Projektart nichts', () => {
        const { container } = render(<ProjektArtChip art={undefined} />)
        expect(container).toBeEmptyDOMElement()
    })
})
