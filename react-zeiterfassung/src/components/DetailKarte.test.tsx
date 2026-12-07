import { fireEvent, render, screen } from '@testing-library/react'
import { MapPin } from 'lucide-react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AdressKarte, DetailKarte, KundenAngaben } from './DetailKarte'
import { openExternalMap } from '../lib/karte'

vi.mock('../lib/karte', async original => ({
    ...(await original<typeof import('../lib/karte')>()),
    openExternalMap: vi.fn(),
}))

afterEach(() => vi.clearAllMocks())

describe('DetailKarte', () => {
    it('zeigt Titel und Inhalt', () => {
        render(<DetailKarte titel="Kunde" icon={MapPin}><p>Max Mustermann</p></DetailKarte>)
        expect(screen.getByText('Kunde')).toBeInTheDocument()
        expect(screen.getByText('Max Mustermann')).toBeInTheDocument()
    })
})

describe('AdressKarte', () => {
    it('zeigt die Adresse und öffnet Karte bzw. Navigation', () => {
        render(<AdressKarte titel="Projektadresse" strasse="Musterstraße 12a" plz="97070" ort="Würzburg" />)
        expect(screen.getByText('Projektadresse')).toBeInTheDocument()
        expect(screen.getByText('Musterstraße 12a')).toBeInTheDocument()
        expect(screen.getByText('97070 Würzburg')).toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: 'Karte' }))
        expect(openExternalMap).toHaveBeenLastCalledWith('Musterstraße 12a 97070 Würzburg', false)
        fireEvent.click(screen.getByRole('button', { name: 'Navigation' }))
        expect(openExternalMap).toHaveBeenLastCalledWith('Musterstraße 12a 97070 Würzburg', true)
    })

    it('zeigt ohne Adresse den Leerhinweis, falls gewünscht', () => {
        render(<AdressKarte titel="Adresse" leerText="Keine Adresse hinterlegt" />)
        expect(screen.getByText('Keine Adresse hinterlegt')).toBeInTheDocument()
        expect(screen.getByRole('button', { name: 'Karte' })).toBeInTheDocument()
    })
})

describe('AdressKarte ohne Straße', () => {
    it('zeigt auf Wunsch einen Ersatz für die fehlende Straße, die Karte sucht nur den Ort', () => {
        render(<AdressKarte titel="Adresse" ort="Würzburg" fehlendeStrasse="-" leerText="Keine Adresse hinterlegt" />)
        expect(screen.getByText('-')).toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: 'Karte' }))
        expect(openExternalMap).toHaveBeenLastCalledWith('Würzburg', false)
    })
})

describe('KundenAngaben', () => {
    it('zeigt Kundennummer und Ansprechpartner', () => {
        render(<KundenAngaben kundennummer="K-1001" ansprechpartner="Erika Musterfrau" />)
        expect(screen.getByText('Kundennummer')).toBeInTheDocument()
        expect(screen.getByText('K-1001')).toBeInTheDocument()
        expect(screen.getByText('Ansprechpartner')).toBeInTheDocument()
        expect(screen.getByText('Erika Musterfrau')).toBeInTheDocument()
    })

    it('ohne Angaben erscheint nichts', () => {
        const { container } = render(<KundenAngaben />)
        expect(container).toBeEmptyDOMElement()
    })
})
