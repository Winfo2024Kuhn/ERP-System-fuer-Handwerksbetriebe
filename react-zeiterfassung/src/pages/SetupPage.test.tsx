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
describe('Aufbau der Seite', () => {
  /** Rose gefüllt = Hauptaktion. Davon gibt es je Zustand genau eine. */
  const gefuellt = () => screen.getAllByRole('button').filter(knopf => knopf.classList.contains('bg-rose-600')).map(knopf => knopf.textContent)

  it('heißt Handwerkerprogramm und nicht mehr Zeiterfassung', () => {
    const { container } = render(<SetupPage onTokenScanned={vi.fn()} />)
    expect(screen.getByRole('heading', { level: 1, name: 'Handwerkerprogramm' })).toBeInTheDocument()
    expect(container.textContent).not.toMatch(/Zeiterfassung/)
  })

  it('hat je Zustand genau eine gefüllte Hauptaktion', () => {
    render(<SetupPage onTokenScanned={vi.fn()} />)
    const umschalter = screen.getByRole('button', { name: 'Code von Hand eingeben' })
    expect(umschalter).toHaveAttribute('aria-expanded', 'false')
    expect(gefuellt()).toEqual(['Kamera öffnen & QR-Code scannen'])

    fireEvent.click(umschalter)
    expect(umschalter).toHaveAttribute('aria-expanded', 'true')
    expect(gefuellt()).toEqual(['Anmelden'])
  })

  it('erklärt den Weg zum QR-Code als Liste, außer bei der Handeingabe', () => {
    render(<SetupPage onTokenScanned={vi.fn()} />)
    expect(screen.getByRole('heading', { name: 'So kommst du an deinen QR-Code' })).toBeInTheDocument()
    expect(screen.getAllByRole('listitem')).toHaveLength(3)

    fireEvent.click(screen.getByRole('button', { name: 'Code von Hand eingeben' }))
    expect(screen.queryByRole('heading', { name: 'So kommst du an deinen QR-Code' })).not.toBeInTheDocument()
  })

  it('zeigt Anmeldefehler ohne eigenen Alarm, den gibt schon der Toast', () => {
    render(<SetupPage error="Code ungültig." onTokenScanned={vi.fn()} />)
    expect(screen.getByText('Code ungültig.')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('meldet eine nicht erreichbare Kamera als Alarm', async () => {
    const konsole = vi.spyOn(console, 'error').mockImplementation(() => {})
    render(<SetupPage onTokenScanned={vi.fn()} />)
    fireEvent.click(screen.getByRole('button', { name: /Kamera öffnen/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Kamera konnte nicht geöffnet werden.')
    konsole.mockRestore()
  })

  it('bietet die Anleitung zum Ablegen als App an', () => {
    render(<SetupPage onTokenScanned={vi.fn()} />)
    expect(screen.getByRole('button', { name: /Als App aufs Handy legen/ })).toBeInTheDocument()
  })
})
