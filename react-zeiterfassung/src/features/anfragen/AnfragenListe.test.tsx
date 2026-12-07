import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { AnfragenListe } from './AnfragenListe'

describe('AnfragenListe', () => {
    it('zeigt Bauvorhaben, Kunde und Ort (Baustelle vor Kunde); ein Tipp wählt die Anfrage', () => {
        const waehle = vi.fn()
        render(<AnfragenListe anfragen={[
            { id: 1, bauvorhaben: 'Vordach', kundenName: 'Max Mustermann', projektOrt: 'Würzburg', kundenOrt: 'Kitzingen' },
            { id: 2, bauvorhaben: 'Zaun', kundenName: 'Erika Musterfrau', kundenOrt: 'Kitzingen' },
        ]} onWaehle={waehle} />)
        expect(screen.getByText('Würzburg')).toBeInTheDocument()
        expect(screen.getAllByText('Kitzingen')).toHaveLength(1)
        fireEvent.click(screen.getByRole('button', { name: /Zaun/ }))
        expect(waehle).toHaveBeenCalledWith(2)
    })

    it('ohne Anfragen steht ein Hinweis', () => {
        render(<AnfragenListe anfragen={[]} onWaehle={() => {}} />)
        expect(screen.getByText('Keine Anfragen gefunden')).toBeInTheDocument()
    })
})
