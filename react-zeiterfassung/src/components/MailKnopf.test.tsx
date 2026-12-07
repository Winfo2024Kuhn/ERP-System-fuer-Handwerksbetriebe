import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { MailKnopf } from './MailKnopf'
import { KONTAKT_KNOPF } from './kontaktKnopf'

describe('MailKnopf', () => {
    it('öffnet das Mailprogramm mit der Adresse', () => {
        render(<MailKnopf email="max@mustermann.example" />)
        const link = screen.getByRole('link', { name: /E-Mail.*max@mustermann\.example.*Schreiben/ })
        expect(link).toHaveAttribute('href', 'mailto:max@mustermann.example')
    })

    it('sieht aus wie der Anruf-Knopf', () => {
        render(<MailKnopf email="max@mustermann.example" />)
        expect(screen.getByRole('link').className).toBe(KONTAKT_KNOPF)
    })

    it('bricht eine lange Adresse um, bevorzugt nach @ und vor Punkten, statt sie abzuschneiden', () => {
        render(<MailKnopf email="buchhaltung.niederlassungen@mustermann.example" />)
        const adresse = screen.getByText((_, el) => el?.textContent === 'buchhaltung.niederlassungen@mustermann.example' && el.tagName === 'SPAN')
        expect(adresse).toHaveClass('[overflow-wrap:anywhere]')
        expect(adresse).not.toHaveClass('truncate')
        expect(adresse.querySelectorAll('wbr')).toHaveLength(3)
    })

    it('zeigt eine Adresse mit Kopfzeilen-Anhängsel nur als Text, ohne Link', () => {
        render(<MailKnopf email="x@y.example?bcc=fremd@z.example" />)
        expect(screen.queryByRole('link')).not.toBeInTheDocument()
        expect(screen.getByText('x@y.example?bcc=fremd@z.example')).toBeInTheDocument()
    })

    it('ohne Adresse steht ein Hinweis', () => {
        render(<MailKnopf email="  " />)
        expect(screen.getByText('Keine E-Mail hinterlegt')).toBeInTheDocument()
        expect(screen.queryByRole('link')).not.toBeInTheDocument()
    })
})
