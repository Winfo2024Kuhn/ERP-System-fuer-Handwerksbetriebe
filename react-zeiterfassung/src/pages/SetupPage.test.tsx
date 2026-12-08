import { describe, it, expect, vi, afterEach } from 'vitest'
import { render, screen, fireEvent, act, cleanup } from '@testing-library/react'
import SetupPage from './SetupPage'
vi.mock('html5-qrcode', () => ({ Html5Qrcode: vi.fn() }))
afterEach(() => { cleanup(); vi.useRealTimers() })
describe('Anmeldesperre', () => {
  it('verhindert Eingabe und QR-Anmeldung bis der Countdown abgelaufen ist', () => {
    vi.useFakeTimers(); vi.setSystemTime(new Date('2026-10-09T10:00:00Z'))
    const login = vi.fn()
    render(<SetupPage retryAt={Date.now() + 2000} onTokenScanned={login} />)
    fireEvent.click(screen.getByText('Code von Hand eingeben'))
    const input = screen.getByPlaceholderText('Code eingeben …')
    fireEvent.change(input, { target: { value: 'test-token' } })
    expect(screen.getByRole('button', { name: 'Anmelden' })).toBeDisabled()
    expect(screen.getByRole('button', { name: /Kamera öffnen/ })).toBeDisabled()
    fireEvent.keyDown(input, { key: 'Enter' })
    expect(login).not.toHaveBeenCalled()
    act(() => vi.advanceTimersByTime(2000))
    expect(screen.getByRole('button', { name: 'Anmelden' })).toBeEnabled()
    fireEvent.click(screen.getByRole('button', { name: 'Anmelden' }))
    expect(login).toHaveBeenCalledWith('test-token')
  })
})
describe('Code von Hand eingeben', () => {
  it('blendet den Code per Augen-Symbol ein und wieder aus, damit Tippfehler sichtbar sind', () => {
    render(<SetupPage onTokenScanned={vi.fn()} />)
    fireEvent.click(screen.getByText('Code von Hand eingeben'))
    const input = screen.getByLabelText('Persönlicher Anmelde-Code')
    expect(input).toHaveAttribute('type', 'password')

    fireEvent.click(screen.getByRole('button', { name: 'Code anzeigen' }))
    expect(input).toHaveAttribute('type', 'text')
    expect(screen.getByRole('button', { name: 'Code verbergen' })).toHaveAttribute('aria-pressed', 'true')

    fireEvent.click(screen.getByRole('button', { name: 'Code verbergen' }))
    expect(input).toHaveAttribute('type', 'password')
  })

  it('löst mit dem Augen-Symbol keine Anmeldung aus', () => {
    const login = vi.fn()
    render(<SetupPage onTokenScanned={login} />)
    fireEvent.click(screen.getByText('Code von Hand eingeben'))
    fireEvent.change(screen.getByPlaceholderText('Code eingeben …'), { target: { value: 'test-token' } })
    fireEvent.click(screen.getByRole('button', { name: 'Code anzeigen' }))
    expect(login).not.toHaveBeenCalled()
  })

  it('spricht in sichtbaren Texten vom Code, nicht vom Token', () => {
    const { container } = render(<SetupPage onTokenScanned={vi.fn()} />)
    fireEvent.click(screen.getByText('Code von Hand eingeben'))
    expect(container.textContent).not.toMatch(/Token/)
  })
})
describe('Abgemeldetes Handy', () => {
  it('sagt klar, dass das Handy abgemeldet ist und was zu tun ist', () => {
    render(<SetupPage abgemeldet onTokenScanned={vi.fn()} />)
    expect(screen.getByRole('status')).toHaveTextContent('Dieses Handy ist abgemeldet. Bitte im Büro einen neuen QR-Code holen und scannen.')
  })

  it('zeigt den Hinweis ohne Abmeldung nicht', () => {
    render(<SetupPage onTokenScanned={vi.fn()} />)
    expect(screen.queryByText(/Dieses Handy ist abgemeldet/)).not.toBeInTheDocument()
  })
})
