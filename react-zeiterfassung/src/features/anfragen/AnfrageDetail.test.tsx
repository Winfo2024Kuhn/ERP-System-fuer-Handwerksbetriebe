import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { AnfrageDetail } from './AnfrageDetail'
import type { Anfrage } from './anfrage'

const anfrage: Anfrage = {
    id: 11, bauvorhaben: 'Vordach', kundenName: 'Max Mustermann',
    kundennummer: 'K-1001', ansprechpartner: 'Erika Musterfrau',
    projektStrasse: 'Musterstraße 12a', projektPlz: '97070', projektOrt: 'Würzburg',
    kundenTelefon: '0931 123456', kundenMobil: '0151 12345678',
}

function zeige(a: Anfrage = anfrage) {
    const fotos = vi.fn()
    render(
        <MemoryRouter initialEntries={['/anfragen?id=11']}>
            <Routes>
                <Route path="/anfragen" element={<AnfrageDetail anfrage={a} bilder={[]} detailLaedt={false} laeuftHoch={false} onFotosHinzufuegen={fotos} />} />
                <Route path="/anfragen/:id/notizen" element={<p>Notizen geöffnet</p>} />
            </Routes>
        </MemoryRouter>,
    )
    return { fotos }
}

describe('AnfrageDetail', () => {
    it('zeigt Bilder, Projektadresse und Kunde mit Angaben und Anruf', () => {
        zeige()
        expect(screen.getByText('Anfrage-Bilder')).toBeInTheDocument()
        expect(screen.getByText('Projektadresse')).toBeInTheDocument()
        expect(screen.getByText('Musterstraße 12a')).toBeInTheDocument()
        expect(screen.getByText('K-1001')).toBeInTheDocument()
        expect(screen.getByRole('button', { name: /2 Nummern verfügbar/ })).toBeInTheDocument()
    })

    it('ohne Straße keine Adresskarte', () => {
        zeige({ ...anfrage, projektStrasse: undefined })
        expect(screen.queryByText('Projektadresse')).not.toBeInTheDocument()
    })

    it('Bau Tagebuch führt zu den Notizen der Anfrage', () => {
        zeige()
        fireEvent.click(screen.getByRole('button', { name: /Bau Tagebuch/ }))
        expect(screen.getByText('Notizen geöffnet')).toBeInTheDocument()
    })
})
