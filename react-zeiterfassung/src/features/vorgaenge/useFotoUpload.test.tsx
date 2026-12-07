import type { ReactNode } from 'react'
import { act, renderHook, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ToastProvider } from '../../components/ui/toast'
import { sendeFoto } from '../../lib/fotoUpload'
import { useFotoUpload } from './useFotoUpload'

vi.mock('../../lib/fotoUpload', async original => ({
    ...(await original<typeof import('../../lib/fotoUpload')>()),
    sendeFoto: vi.fn(),
}))

const senden = vi.mocked(sendeFoto)
const wrapper = ({ children }: { children: ReactNode }) => <ToastProvider>{children}</ToastProvider>
const datei = (name: string) => new File(['x'], name, { type: 'image/jpeg' })
const adresse = (id: number) => `/api/projekte/${id}/dokumente?gruppe=BILDER`

function dateiListe(...dateien: File[]): FileList {
    return Object.assign([...dateien], { item: (i: number) => dateien[i] }) as unknown as FileList
}

beforeEach(() => {
    let zaehler = 0
    URL.createObjectURL = vi.fn(() => `blob:foto-${++zaehler}`)
    URL.revokeObjectURL = vi.fn()
})
afterEach(() => vi.clearAllMocks())

describe('useFotoUpload', () => {
    it('merkt Fotos vor, entfernt einzelne und verwirft alle beim Schließen', () => {
        const { result } = renderHook(() => useFotoUpload({ eintragId: 7, adresse, mitarbeiterId: 1, nachHochladen: vi.fn() }), { wrapper })
        act(() => result.current.oeffnen())
        act(() => result.current.hinzufuegen(dateiListe(datei('a.jpg'), datei('b.jpg'))))
        expect(result.current.fotos.map(f => f.file.name)).toEqual(['a.jpg', 'b.jpg'])

        act(() => result.current.entfernen(0))
        expect(result.current.fotos.map(f => f.file.name)).toEqual(['b.jpg'])
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:foto-1')

        act(() => result.current.schliessen())
        expect(result.current.offen).toBe(false)
        expect(result.current.fotos).toEqual([])
    })

    it('schickt jedes Foto einzeln mit Mitarbeiter, lädt die Bilder neu und schließt', async () => {
        senden.mockResolvedValue(undefined)
        const nachHochladen = vi.fn().mockResolvedValue(undefined)
        const { result } = renderHook(() => useFotoUpload({ eintragId: 7, adresse, mitarbeiterId: 1, nachHochladen }), { wrapper })
        act(() => result.current.oeffnen())
        act(() => result.current.hinzufuegen(dateiListe(datei('a.jpg'), datei('b.jpg'))))

        await act(() => result.current.hochladen())
        expect(senden).toHaveBeenCalledTimes(2)
        expect(senden).toHaveBeenCalledWith('/api/projekte/7/dokumente?gruppe=BILDER', expect.any(File), { headers: { 'X-Mitarbeiter-Id': '1' } })
        expect(nachHochladen).toHaveBeenCalledTimes(1)
        expect(result.current.offen).toBe(false)
        expect(result.current.fotos).toEqual([])
        expect(result.current.laeuft).toBe(false)
        expect(result.current.fortschritt).toBeNull()
    })

    it('behält ein fehlgeschlagenes Foto mit Grund und meldet den Fehler', async () => {
        const { FotoUploadFehler } = await import('../../lib/fotoUpload')
        senden.mockImplementation(async (_url, file) => {
            if (file.name === 'riesig.jpg') throw new FotoUploadFehler('zu-gross', 413)
        })
        const { result } = renderHook(() => useFotoUpload({ eintragId: 7, adresse, mitarbeiterId: null, nachHochladen: vi.fn() }), { wrapper })
        act(() => result.current.oeffnen())
        act(() => result.current.hinzufuegen(dateiListe(datei('a.jpg'), datei('riesig.jpg'))))

        await act(() => result.current.hochladen())
        expect(senden).toHaveBeenCalledWith(expect.any(String), expect.any(File), { headers: {} })
        expect(result.current.offen).toBe(true)
        expect(result.current.fotos).toHaveLength(1)
        expect(result.current.fotos[0].fehler).toBe('Foto zu groß')
        expect(await screen.findByRole('alert')).toHaveTextContent('Foto zu groß')
    })

    it('verwirft vorgemerkte Fotos, wenn ein anderer Eintrag geöffnet wird', () => {
        const { result, rerender } = renderHook(
            ({ id }) => useFotoUpload({ eintragId: id, adresse, mitarbeiterId: 1, nachHochladen: vi.fn() }),
            { wrapper, initialProps: { id: 7 as number | null } },
        )
        act(() => result.current.hinzufuegen(dateiListe(datei('a.jpg'))))
        rerender({ id: 8 })
        expect(result.current.fotos).toEqual([])
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:foto-1')
    })

    it('lädt nach dem Verlassen nicht neu und schließt das Fenster', async () => {
        let freigeben: () => void = () => {}
        senden.mockImplementation(() => new Promise(fertig => { freigeben = () => fertig(undefined) }))
        const nachHochladen = vi.fn()
        const { result, rerender } = renderHook(
            ({ id }) => useFotoUpload({ eintragId: id, adresse, mitarbeiterId: 1, nachHochladen }),
            { wrapper, initialProps: { id: 7 as number | null } },
        )
        act(() => result.current.oeffnen())
        act(() => result.current.hinzufuegen(dateiListe(datei('a.jpg'))))
        let laeuft: Promise<void> = Promise.resolve()
        act(() => { laeuft = result.current.hochladen() })
        await waitFor(() => expect(senden).toHaveBeenCalledTimes(1))
        rerender({ id: null })
        await act(async () => { freigeben(); await laeuft })
        expect(nachHochladen).not.toHaveBeenCalled()
        expect(result.current.offen).toBe(false)
    })
})
