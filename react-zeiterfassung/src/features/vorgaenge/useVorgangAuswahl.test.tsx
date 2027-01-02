import type { ReactNode } from 'react'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { act, renderHook, screen, waitFor } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/ui/toast'
import { useVorgangAuswahl } from './useVorgangAuswahl'

interface Eintrag { id: number; name: string }

const liste: Eintrag[] = [{ id: 1, name: 'Musterhaus' }, { id: 2, name: 'Hoftor' }]
const bild = { id: 5, name: 'dach.jpg', url: '/bild/5' }

function umgebung(start: string) {
    return ({ children }: { children: ReactNode }) => (
        <MemoryRouter initialEntries={[start]}><ToastProvider>{children}</ToastProvider></MemoryRouter>
    )
}

function aufbau(start: string, optionen: Partial<Parameters<typeof useVorgangAuswahl<Eintrag>>[0]> = {}) {
    const ladeBilder = optionen.ladeBilder ?? vi.fn().mockResolvedValue([bild])
    const ladeEinzeln = optionen.ladeEinzeln ?? vi.fn().mockResolvedValue(null)
    const hook = renderHook(
        ({ laedt }) => ({
            auswahl: useVorgangAuswahl<Eintrag>({ liste, listeLaedt: laedt, ladeEinzeln, ladeBilder, nichtGefunden: 'Auftrag konnte nicht geladen werden.' }),
            ort: useLocation(),
        }),
        { wrapper: umgebung(start), initialProps: { laedt: false } },
    )
    return { ...hook, ladeBilder, ladeEinzeln }
}

describe('useVorgangAuswahl', () => {
    it('öffnet den Eintrag aus der Adresse und lädt seine Bilder', async () => {
        const { result, ladeBilder } = aufbau('/projekte?id=1')
        await waitFor(() => expect(result.current.auswahl.ausgewaehlt?.name).toBe('Musterhaus'))
        await waitFor(() => expect(result.current.auswahl.detailLaedt).toBe(false))
        expect(ladeBilder).toHaveBeenCalledWith(1)
        expect(result.current.auswahl.bilder).toEqual([bild])
    })

    it('wartet, bis die Liste geladen ist', async () => {
        const { result, rerender, ladeEinzeln } = aufbau('/projekte?id=1')
        rerender({ laedt: true })
        expect(result.current.auswahl.ausgewaehlt).toBeNull()
        expect(ladeEinzeln).not.toHaveBeenCalled()
        rerender({ laedt: false })
        await waitFor(() => expect(result.current.auswahl.ausgewaehlt?.id).toBe(1))
    })

    it('lädt einen Eintrag außerhalb der Liste direkt', async () => {
        const ladeEinzeln = vi.fn().mockResolvedValue({ id: 9, name: 'Abgeschlossen' })
        const { result } = aufbau('/projekte?id=9', { ladeEinzeln })
        await waitFor(() => expect(result.current.auswahl.ausgewaehlt?.name).toBe('Abgeschlossen'))
        expect(ladeEinzeln).toHaveBeenCalledWith(9)
    })

    it('meldet einen unbekannten Eintrag und nimmt ihn aus der Adresse', async () => {
        const { result } = aufbau('/projekte?id=9')
        expect(await screen.findByText('Auftrag konnte nicht geladen werden.')).toBeInTheDocument()
        await waitFor(() => expect(result.current.ort.search).toBe(''))
        expect(result.current.auswahl.ausgewaehlt).toBeNull()
    })

    it('wählen und zurück schreiben die Adresse', async () => {
        const { result } = aufbau('/projekte')
        act(() => result.current.auswahl.waehle(2))
        await waitFor(() => expect(result.current.auswahl.ausgewaehlt?.name).toBe('Hoftor'))
        expect(result.current.ort.search).toBe('?id=2')
        act(() => result.current.auswahl.zurueck())
        await waitFor(() => expect(result.current.auswahl.ausgewaehlt).toBeNull())
        expect(result.current.auswahl.bilder).toEqual([])
    })

    it('meldet, wenn die Bilder nicht geladen werden konnten', async () => {
        const ladeBilder = vi.fn().mockRejectedValue(new Error('500'))
        const { result } = aufbau('/projekte?id=1', { ladeBilder })
        expect(await screen.findByText('Bilder konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.')).toBeInTheDocument()
        // Der Toast steht schon im DOM, bevor der Hook seinen neuen Stand herausgibt.
        await waitFor(() => expect(result.current.auswahl.ausgewaehlt?.id).toBe(1))
        await waitFor(() => expect(result.current.auswahl.detailLaedt).toBe(false))
    })

    it('lädt die Bilder auf Wunsch neu', async () => {
        const { result, ladeBilder } = aufbau('/projekte?id=1')
        await waitFor(() => expect(result.current.auswahl.bilder).toEqual([bild]))
        await act(() => result.current.auswahl.bilderNeuLaden())
        expect(ladeBilder).toHaveBeenCalledTimes(2)
    })
})
