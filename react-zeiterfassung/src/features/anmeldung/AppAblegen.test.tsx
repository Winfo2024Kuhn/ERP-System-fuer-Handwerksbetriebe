import { afterEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { AppAblegen } from './AppAblegen'

const ANDROID = 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 Chrome/140.0.0.0 Mobile Safari/537.36'

function oeffne() {
    fireEvent.click(screen.getByRole('button', { name: /Als App aufs Handy legen/ }))
    return within(screen.getByRole('dialog', { name: 'Als App aufs Handy legen' }))
}

afterEach(() => {
    cleanup()
    vi.restoreAllMocks()
})

describe('AppAblegen', () => {
    it('zeigt ohne Android-Kennung die iPhone-Schritte und den Hinweis zur Reihenfolge', () => {
        render(<AppAblegen />)
        const anleitung = oeffne()
        expect(anleitung.getByRole('button', { name: 'iPhone' })).toHaveAttribute('aria-pressed', 'true')
        expect(anleitung.getByText('Diese Seite in Safari öffnen')).toBeInTheDocument()
        expect(anleitung.getByText('„Zu Home-Bildschirm hinzufügen“ antippen')).toBeInTheDocument()
        expect(anleitung.getByText(/Erst ablegen, dann anmelden/)).toBeInTheDocument()
        expect(anleitung.getAllByRole('listitem')).toHaveLength(5)
    })

    it('wählt auf Android die Android-Schritte vor', () => {
        vi.spyOn(window.navigator, 'userAgent', 'get').mockReturnValue(ANDROID)
        render(<AppAblegen />)
        const anleitung = oeffne()
        expect(anleitung.getByRole('button', { name: 'Android' })).toHaveAttribute('aria-pressed', 'true')
        expect(anleitung.getByText('Diese Seite in Chrome öffnen')).toBeInTheDocument()
        expect(anleitung.queryByText(/Erst ablegen, dann anmelden/)).not.toBeInTheDocument()
        expect(anleitung.getAllByRole('listitem')).toHaveLength(4)
    })

    it('schaltet zwischen iPhone und Android um', () => {
        render(<AppAblegen />)
        const anleitung = oeffne()
        fireEvent.click(anleitung.getByRole('button', { name: 'Android' }))
        expect(anleitung.getByText('Diese Seite in Chrome öffnen')).toBeInTheDocument()
        expect(anleitung.queryByText('Diese Seite in Safari öffnen')).not.toBeInTheDocument()
        fireEvent.click(anleitung.getByRole('button', { name: 'iPhone' }))
        expect(anleitung.getByText('Diese Seite in Safari öffnen')).toBeInTheDocument()
    })

    it('verschwindet, wenn die Seite schon als App läuft', () => {
        vi.spyOn(window, 'matchMedia').mockReturnValue({ matches: true } as MediaQueryList)
        render(<AppAblegen />)
        expect(screen.queryByRole('button', { name: /Als App aufs Handy legen/ })).not.toBeInTheDocument()
    })
})
