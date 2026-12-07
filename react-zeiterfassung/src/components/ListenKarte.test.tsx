import { fireEvent, render, screen } from '@testing-library/react'
import { Briefcase } from 'lucide-react'
import { describe, expect, it, vi } from 'vitest'
import { LadeKreis, LeerHinweis, ListenKarte } from './ListenKarte'

describe('ListenKarte', () => {
    it('ist ein Knopf mit Farbrückmeldung statt Zierbewegung', () => {
        const waehle = vi.fn()
        render(<ListenKarte icon={Briefcase} onClick={waehle}><p>Musterhaus</p></ListenKarte>)
        const knopf = screen.getByRole('button', { name: /Musterhaus/ })
        fireEvent.click(knopf)
        expect(waehle).toHaveBeenCalledTimes(1)
        expect(knopf).toHaveClass('transition-colors')
        expect(knopf.className).not.toMatch(/transition-all/)
    })

    it('zeigt rechts den Pfeil oder einen eigenen Inhalt', () => {
        const { rerender, container } = render(<ListenKarte icon={Briefcase} onClick={() => {}}>x</ListenKarte>)
        expect(container.querySelectorAll('svg')).toHaveLength(2)
        rerender(<ListenKarte icon={Briefcase} onClick={() => {}} rechts={<span>P-2026-001</span>}>x</ListenKarte>)
        expect(screen.getByText('P-2026-001')).toBeInTheDocument()
    })
})

describe('LeerHinweis und LadeKreis', () => {
    it('Leer und Laden sind verschieden', () => {
        render(<><LeerHinweis icon={Briefcase} text="Keine Projekte gefunden" /><LadeKreis label="Projekte werden geladen" /></>)
        expect(screen.getByText('Keine Projekte gefunden')).toBeInTheDocument()
        expect(screen.getByRole('status', { name: 'Projekte werden geladen' })).toBeInTheDocument()
    })
})
