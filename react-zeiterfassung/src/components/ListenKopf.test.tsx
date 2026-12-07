import { fireEvent, render, screen } from '@testing-library/react'
import { Briefcase } from 'lucide-react'
import { describe, expect, it, vi } from 'vitest'
import { ListenKopf } from './ListenKopf'

describe('ListenKopf', () => {
    it('zeigt Titel und Untertitel und führt zurück', () => {
        const zurueck = vi.fn()
        render(<ListenKopf icon={Briefcase} titel="Musterhaus" untertitel="P-2026-001" onZurueck={zurueck} />)
        expect(screen.getByRole('heading', { level: 1, name: 'Musterhaus' })).toBeInTheDocument()
        expect(screen.getByText('P-2026-001')).toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: 'Zurück' }))
        expect(zurueck).toHaveBeenCalledTimes(1)
        expect(screen.queryByRole('button', { name: /aktualisieren/ })).not.toBeInTheDocument()
    })

    it('Aktualisieren-Knopf dreht sich beim Laden, Knöpfe ohne Zierbewegung', () => {
        const aktualisieren = vi.fn()
        render(<ListenKopf icon={Briefcase} titel="Projekte" onZurueck={() => {}}
            aktualisieren={{ label: 'Projekte aktualisieren', onClick: aktualisieren, dreht: true }} />)
        const knopf = screen.getByRole('button', { name: 'Projekte aktualisieren' })
        fireEvent.click(knopf)
        expect(aktualisieren).toHaveBeenCalledTimes(1)
        expect(knopf.querySelector('svg')).toHaveClass('animate-sync-spin')
        for (const k of screen.getAllByRole('button')) {
            expect(k).toHaveClass('transition-colors', 'h-11', 'w-11')
            expect(k.className).not.toMatch(/transition-all|scale/)
        }
    })
})
