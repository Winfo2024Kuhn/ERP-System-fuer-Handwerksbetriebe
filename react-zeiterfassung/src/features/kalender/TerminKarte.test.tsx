import { render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { terminAusEintrag } from './kalenderDaten'
import type { KalenderEintrag } from './typen'
import { TerminKarte } from './TerminKarte'

/** Erledigte Antwortfristen in der Tagesliste. Nur Dummy-Daten. */

const frist = (erledigtAm: string | null) => terminAusEintrag({
    id: 5, titel: 'Antwort an Max Mustermann', beschreibung: null, datum: '2026-12-17', startZeit: null, endeZeit: null,
    ganztaegig: true, farbe: null, projektId: null, projektName: null, kundeId: null, kundeName: null, lieferantId: null,
    lieferantName: null, anfrageId: 42, anfrageBetreff: 'Geländer Mustermann', erstellerId: null, erstellerName: null,
    teilnehmer: [], art: 'ANFRAGE_FRIST', erledigtAm,
} satisfies KalenderEintrag)

describe('TerminKarte – Antwortfrist', () => {
    it('streicht eine erledigte Frist durch, blasst sie ab und sagt es auch in Worten', () => {
        render(<TerminKarte termin={frist('2026-12-15T10:12:00')} onClick={vi.fn()} />)
        const titel = screen.getByText('Antwort an Max Mustermann')
        expect(titel).toHaveClass('line-through')
        expect(screen.getByRole('button')).toHaveClass('opacity-60')
        expect(screen.getByText('Erledigt')).toBeInTheDocument()
    })

    it('zeigt eine offene Frist normal', () => {
        render(<TerminKarte termin={frist(null)} onClick={vi.fn()} />)
        expect(screen.getByText('Antwort an Max Mustermann')).not.toHaveClass('line-through')
        expect(screen.getByRole('button')).not.toHaveClass('opacity-60')
        expect(screen.queryByText('Erledigt')).not.toBeInTheDocument()
    })
})
