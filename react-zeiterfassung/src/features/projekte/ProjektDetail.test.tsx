import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { ProjektDetail } from './ProjektDetail'

const projekt = {
    id: 1, name: 'Musterhaus', projektNummer: 'P-2026-001', kundenName: 'Max Mustermann',
    kundennummer: 'K-1001', ansprechpartner: 'Erika Musterfrau',
    kundenStrasse: 'Kundenweg 1', kundenPlz: '97000', kundenOrt: 'Kundenstadt',
    projektStrasse: 'Musterstraße 12a', projektPlz: '97070', projektOrt: 'Würzburg',
    kundenTelefon: '0931 123456',
}

function zeige(p = projekt, props: Partial<Parameters<typeof ProjektDetail>[0]> = {}) {
    const fotos = vi.fn()
    render(
        <MemoryRouter initialEntries={['/projekte?id=1']}>
            <Routes>
                <Route path="/projekte" element={<ProjektDetail projekt={p} bilder={[]} detailLaedt={false} laeuftHoch={false} onFotosHinzufuegen={fotos} {...props} />} />
                <Route path="/projekte/:id/notizen" element={<p>Notizen geöffnet</p>} />
            </Routes>
        </MemoryRouter>,
    )
    return { fotos }
}

describe('ProjektDetail', () => {
    it('zeigt Bilder, Kundeninformationen, Projektadresse und Kunde mit Anruf', () => {
        zeige()
        expect(screen.getByText('Projektbilder')).toBeInTheDocument()
        expect(screen.getByText('Kundeninformationen')).toBeInTheDocument()
        expect(screen.getByText('K-1001')).toBeInTheDocument()
        expect(screen.getByText('Projektadresse')).toBeInTheDocument()
        expect(screen.getByText('Musterstraße 12a')).toBeInTheDocument()
        expect(screen.getByText('97070 Würzburg')).toBeInTheDocument()
        expect(screen.getByRole('link', { name: /Anrufen/ })).toHaveAttribute('href', 'tel:0931 123456')
    })

    it('nimmt ohne Projektadresse die Kundenadresse und lässt leere Kundeninformationen weg', () => {
        zeige({ ...projekt, projektStrasse: undefined, projektPlz: undefined, projektOrt: undefined, kundennummer: undefined, ansprechpartner: undefined } as never)
        expect(screen.getByText('Kundenweg 1')).toBeInTheDocument()
        expect(screen.getByText('97000 Kundenstadt')).toBeInTheDocument()
        expect(screen.queryByText('Kundeninformationen')).not.toBeInTheDocument()
    })

    it('Bau Tagebuch führt zu den Notizen, Plus zum Foto-Dialog', () => {
        const { fotos } = zeige()
        fireEvent.click(screen.getByRole('button', { name: 'Fotos hinzufügen' }))
        expect(fotos).toHaveBeenCalledTimes(1)
        fireEvent.click(screen.getByRole('button', { name: /Bau Tagebuch/ }))
        expect(screen.getByText('Notizen geöffnet')).toBeInTheDocument()
    })

    it('beim Laden nur der Ladekreis', () => {
        zeige(projekt, { detailLaedt: true })
        expect(screen.getByRole('status')).toBeInTheDocument()
        expect(screen.queryByText('Projektbilder')).not.toBeInTheDocument()
    })
})
