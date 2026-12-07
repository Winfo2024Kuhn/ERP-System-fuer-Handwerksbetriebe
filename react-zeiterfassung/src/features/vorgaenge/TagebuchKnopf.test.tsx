import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { TagebuchKnopf } from './TagebuchKnopf'

describe('TagebuchKnopf', () => {
    it('öffnet das Bau-Tagebuch, neutral und ohne Zierbewegung', () => {
        const oeffnen = vi.fn()
        render(<TagebuchKnopf untertitel="Einträge und Infos" onClick={oeffnen} />)
        const knopf = screen.getByRole('button', { name: /Bau Tagebuch.*Einträge und Infos/ })
        fireEvent.click(knopf)
        expect(oeffnen).toHaveBeenCalledTimes(1)
        expect(knopf).toHaveClass('transition-colors')
        expect(knopf.className).not.toMatch(/transition-all|transition-transform|scale/)
        expect(knopf.innerHTML).not.toMatch(/violet|amber/)
    })
})
