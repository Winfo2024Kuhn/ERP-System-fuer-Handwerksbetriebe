import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { KundeDetail } from './KundeDetail'

describe('KundeDetail', () => {
    it('zeigt Kundeninformationen, Anruf, E-Mail und Adresse', () => {
        render(<KundeDetail kunde={{
            id: 1, name: 'Max Mustermann', kundennummer: 'K-1001', ansprechspartner: 'Erika Musterfrau',
            strasse: 'Musterstraße 12a', plz: '97070', ort: 'Würzburg', telefon: '0931 123456', email: 'max@mustermann.example',
        }} />)
        expect(screen.getByText('Kundeninformationen')).toBeInTheDocument()
        expect(screen.getByText('Erika Musterfrau')).toBeInTheDocument()
        expect(screen.getByRole('link', { name: /Anrufen/ })).toHaveAttribute('href', 'tel:0931 123456')
        expect(screen.getByRole('link', { name: /Schreiben/ })).toHaveAttribute('href', 'mailto:max@mustermann.example')
        expect(screen.getByText('Adresse')).toBeInTheDocument()
        expect(screen.getByRole('button', { name: 'Navigation' })).toBeInTheDocument()
    })

    it('ohne Angaben, E-Mail und Adresse bleiben nur die Hinweise', () => {
        render(<KundeDetail kunde={{ id: 2, name: 'Erika Musterfrau' }} />)
        expect(screen.queryByText('Kundeninformationen')).not.toBeInTheDocument()
        expect(screen.getByText('Keine Telefonnummer hinterlegt')).toBeInTheDocument()
        expect(screen.getByText('Keine E-Mail hinterlegt')).toBeInTheDocument()
        expect(screen.queryByText('Adresse')).not.toBeInTheDocument()
    })
})
