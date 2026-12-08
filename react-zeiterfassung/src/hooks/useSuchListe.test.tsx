import type { ReactNode } from 'react'
import { act, renderHook, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../components/ui/toast'
import { useSuchListe } from './useSuchListe'

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>

describe('useSuchListe', () => {
    it('lädt ohne Suchbegriff genau einmal', async () => {
        const laden = vi.fn().mockResolvedValue([{ id: 1 }])
        const { result } = renderHook(() => useSuchListe(laden, 'Projekte konnten nicht geladen werden.'), { wrapper })
        expect(result.current.laedt).toBe(true)
        await waitFor(() => expect(result.current.laedt).toBe(false))
        expect(result.current.eintraege).toEqual([{ id: 1 }])
        expect(laden).toHaveBeenCalledTimes(1)
        expect(laden).toHaveBeenCalledWith('')
    })

    it('sucht ab zwei Zeichen entprellt, ein Zeichen lässt die Liste stehen', async () => {
        const laden = vi.fn(async (suche: string) => suche ? [{ id: 2 }] : [{ id: 1 }])
        const { result } = renderHook(() => useSuchListe(laden, 'x'), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))

        act(() => result.current.setSuche('M'))
        await new Promise(r => setTimeout(r, 600))
        expect(laden).toHaveBeenCalledTimes(1)
        expect(result.current.eintraege).toEqual([{ id: 1 }])

        act(() => result.current.setSuche('Muster'))
        await waitFor(() => expect(laden).toHaveBeenCalledWith('Muster'), { timeout: 1500 })
        await waitFor(() => expect(result.current.eintraege).toEqual([{ id: 2 }]))
        expect(laden).toHaveBeenCalledTimes(2)
    })

    it('verwirft die späte Antwort einer älteren Suche', async () => {
        let alteAntwort: (daten: { id: number }[]) => void = () => {}
        const laden = vi.fn()
            .mockResolvedValueOnce([])
            .mockImplementationOnce(() => new Promise(resolve => { alteAntwort = resolve }))
            .mockResolvedValueOnce([{ id: 3 }])
        const { result } = renderHook(() => useSuchListe(laden, 'x'), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))

        act(() => result.current.setSuche('Alt'))
        await waitFor(() => expect(laden).toHaveBeenCalledWith('Alt'), { timeout: 1500 })
        act(() => result.current.setSuche('Neu'))
        await waitFor(() => expect(result.current.eintraege).toEqual([{ id: 3 }]), { timeout: 1500 })
        act(() => alteAntwort([{ id: 99 }]))
        await new Promise(r => setTimeout(r, 0))
        expect(result.current.eintraege).toEqual([{ id: 3 }])
    })

    it('dreht nicht weiter, wenn während einer laufenden Suche auf ein Zeichen gekürzt wird', async () => {
        const laden = vi.fn()
            .mockResolvedValueOnce([{ id: 1 }])
            .mockImplementationOnce(() => new Promise(() => {}))
        const { result } = renderHook(() => useSuchListe(laden, 'x'), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))

        act(() => result.current.setSuche('Mu'))
        await waitFor(() => expect(laden).toHaveBeenCalledWith('Mu'), { timeout: 1500 })
        // setLaedt(true) läuft im selben Timer wie laden(); das Neurendern kann einen Takt später kommen.
        await waitFor(() => expect(result.current.laedt).toBe(true))
        act(() => result.current.setSuche('M'))
        await waitFor(() => expect(result.current.laedt).toBe(false))
        expect(result.current.eintraege).toEqual([{ id: 1 }])
    })

    it('meldet einen Ladefehler als Toast', async () => {
        const laden = vi.fn().mockRejectedValue(new Error('offline'))
        const { result } = renderHook(() => useSuchListe(laden, 'Anfragen konnten nicht geladen werden.'), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))
        expect(await screen.findByText('Anfragen konnten nicht geladen werden.')).toBeInTheDocument()
        expect(result.current.eintraege).toEqual([])
    })
})
