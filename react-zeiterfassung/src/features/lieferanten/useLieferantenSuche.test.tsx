import type { ReactNode } from 'react'
import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/ui/toast'
import { OfflineService } from '../../services/OfflineService'
import { useLieferantenSuche } from './useLieferantenSuche'

vi.mock('../../services/OfflineService', () => ({
    OfflineService: { getLieferanten: vi.fn(), searchLieferanten: vi.fn() },
}))

const getLieferanten = vi.mocked(OfflineService.getLieferanten)
const searchLieferanten = vi.mocked(OfflineService.searchLieferanten)

const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>

describe('useLieferantenSuche', () => {
    beforeEach(() => {
        getLieferanten.mockResolvedValue([{ id: 1, firmenname: 'Muster Stahlhandel' }] as never)
        searchLieferanten.mockResolvedValue([{ id: 2, firmenname: 'Musterbau Beschläge GmbH' }])
    })
    afterEach(() => vi.clearAllMocks())

    it('lädt die Liste einmal und übernimmt firmenname als Namen', async () => {
        const { result } = renderHook(() => useLieferantenSuche(), { wrapper })
        expect(result.current.laedt).toBe(true)
        await waitFor(() => expect(result.current.laedt).toBe(false))
        expect(result.current.lieferanten).toEqual([{ id: 1, firmenname: 'Muster Stahlhandel', lieferantenname: 'Muster Stahlhandel' }])
        expect(getLieferanten).toHaveBeenCalledTimes(1)
    })

    it('sucht ab zwei Zeichen entprellt beim Server', async () => {
        const { result } = renderHook(() => useLieferantenSuche(), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))

        act(() => result.current.setSuche('B'))
        await new Promise(r => setTimeout(r, 600))
        expect(searchLieferanten).not.toHaveBeenCalled()

        act(() => result.current.setSuche('Beschl'))
        await waitFor(() => expect(searchLieferanten).toHaveBeenCalledWith('Beschl'), { timeout: 1500 })
        await waitFor(() => expect(result.current.lieferanten[0]?.lieferantenname).toBe('Musterbau Beschläge GmbH'))
        expect(result.current.laedt).toBe(false)
        expect(searchLieferanten).toHaveBeenCalledTimes(1)
    })

    it('verwirft die späte Antwort einer älteren Suche', async () => {
        let alteAntwort: (daten: unknown) => void = () => {}
        searchLieferanten
            .mockImplementationOnce(() => new Promise(resolve => { alteAntwort = resolve }))
            .mockResolvedValueOnce([{ id: 31, firmenname: 'Muster Stahlhandel' }])
        const { result } = renderHook(() => useLieferantenSuche(), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))

        act(() => result.current.setSuche('Beschl'))
        await waitFor(() => expect(searchLieferanten).toHaveBeenCalledWith('Beschl'), { timeout: 1500 })
        act(() => result.current.setSuche('Stahl'))
        await waitFor(() => expect(searchLieferanten).toHaveBeenCalledWith('Stahl'), { timeout: 1500 })
        await waitFor(() => expect(result.current.laedt).toBe(false))

        await act(async () => { alteAntwort([{ id: 2, firmenname: 'Musterbau Beschläge GmbH' }]) })
        expect(result.current.lieferanten.map(l => l.lieferantenname)).toEqual(['Muster Stahlhandel'])
    })

    it('zeigt bei einem Fehler eine Meldung und hört auf zu laden', async () => {
        getLieferanten.mockRejectedValue(new Error('kaputt'))
        const { result } = renderHook(() => useLieferantenSuche(), { wrapper })
        await waitFor(() => expect(result.current.laedt).toBe(false))
        expect(result.current.lieferanten).toEqual([])
        expect(document.body).toHaveTextContent('Lieferanten konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.')
    })
})
