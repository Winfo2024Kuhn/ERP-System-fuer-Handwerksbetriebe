import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { BilderKarte } from './BilderKarte'

const bilder = [
    { id: 1, name: 'dach-1.jpg', url: '/bild/1', thumbnailUrl: '/bild/1/klein', uploadDatum: '2026-11-30T10:00:00', uploadedByVorname: 'Max', uploadedByNachname: 'Mustermann' },
    { id: 2, name: 'dach-2.jpg', url: '/bild/2' },
]

function zeige(props: Partial<Parameters<typeof BilderKarte>[0]> = {}) {
    const hinzufuegen = vi.fn()
    render(<BilderKarte titel="Projektbilder" bilder={bilder} laeuftHoch={false} onHinzufuegen={hinzufuegen}
        leerHinweis="Oben auf + tippen, um Bilder aufzunehmen." vollansichtAlt="Projektbild Vollansicht" {...props} />)
    return { hinzufuegen }
}

describe('BilderKarte', () => {
    it('zeigt Titel, Anzahl und je Bild Vorschau, Datum und Kürzel', () => {
        zeige()
        expect(screen.getByText('Projektbilder')).toBeInTheDocument()
        expect(screen.getByText('(2)')).toBeInTheDocument()
        expect(screen.getByRole('img', { name: 'dach-1.jpg' })).toHaveAttribute('src', '/bild/1/klein')
        expect(screen.getByRole('img', { name: 'dach-2.jpg' })).toHaveAttribute('src', '/bild/2')
        expect(screen.getByText('30.11.2026')).toBeInTheDocument()
        expect(screen.getByText(/M\. Mustermann/)).toBeInTheDocument()
    })

    it('Bildkacheln geben Farbrückmeldung, keine Zierbewegung', () => {
        zeige()
        const kachel = screen.getByRole('button', { name: 'dach-1.jpg' })
        expect(kachel).toHaveClass('transition-colors')
        expect(kachel.className).not.toMatch(/transition-all/)
    })

    it('ein Tipp aufs Bild öffnet die Vollansicht', async () => {
        zeige()
        fireEvent.click(screen.getByRole('button', { name: 'dach-2.jpg' }))
        expect(await screen.findByRole('dialog')).toBeInTheDocument()
    })

    it('der Plus-Knopf startet das Hinzufügen und ist beim Hochladen gesperrt', () => {
        const { hinzufuegen } = zeige()
        fireEvent.click(screen.getByRole('button', { name: 'Fotos hinzufügen' }))
        expect(hinzufuegen).toHaveBeenCalledTimes(1)
    })

    it('beim Hochladen ist der Plus-Knopf gesperrt', () => {
        zeige({ laeuftHoch: true })
        expect(screen.getByRole('button', { name: 'Fotos hinzufügen' })).toBeDisabled()
    })

    it('ohne Bilder steht der Leerhinweis', () => {
        zeige({ bilder: [] })
        expect(screen.getByText('Noch keine Bilder')).toBeInTheDocument()
        expect(screen.getByText('Oben auf + tippen, um Bilder aufzunehmen.')).toBeInTheDocument()
    })
})
