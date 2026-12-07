import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import { FotoUploadSheet } from './FotoUploadSheet'
import type { FotoUpload } from './useFotoUpload'

const foto = (name: string, fehler?: string) => ({ file: new File(['x'], name), url: `blob:${name}`, fehler })

function upload(teil: Partial<FotoUpload> = {}): FotoUpload {
    return {
        offen: true, oeffnen: vi.fn(), fotos: [], laeuft: false, fortschritt: null,
        hinzufuegen: vi.fn(), entfernen: vi.fn(), schliessen: vi.fn(), hochladen: vi.fn(), ...teil,
    }
}

describe('FotoUploadSheet', () => {
    it('ist zu, solange es nicht geöffnet ist', () => {
        render(<FotoUploadSheet upload={upload({ offen: false })} />)
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })

    it('bietet Kamera und Galerie an; das Galerie-Symbol ist neutral', () => {
        render(<FotoUploadSheet upload={upload()} />)
        const dialog = screen.getByRole('dialog', { name: 'Fotos hochladen' })
        expect(screen.getByRole('heading', { name: 'Bild hinzufügen' })).toBeInTheDocument()
        expect(screen.getByRole('button', { name: /Foto aufnehmen/ })).toBeInTheDocument()
        const galerie = screen.getByRole('button', { name: /Aus Galerie wählen/ })
        expect(galerie.innerHTML).toMatch(/bg-slate-100/)
        expect(dialog.innerHTML).not.toMatch(/blue-/)
        expect(screen.queryByRole('button', { name: /Hochladen/ })).not.toBeInTheDocument()
    })

    it('reicht gewählte Dateien weiter', () => {
        const u = upload()
        const { container } = render(<FotoUploadSheet upload={u} />)
        const galerie = container.ownerDocument.querySelector<HTMLInputElement>('input[type="file"][multiple]')!
        const datei = new File(['x'], 'a.jpg')
        fireEvent.change(galerie, { target: { files: [datei] } })
        expect(u.hinzufuegen).toHaveBeenCalledTimes(1)
    })

    it('zeigt vorgemerkte Fotos mit Fehlergrund und lädt hoch', () => {
        const u = upload({ fotos: [foto('a.jpg'), foto('b.jpg', 'Foto zu groß')] })
        render(<FotoUploadSheet upload={u} />)
        expect(screen.getByRole('heading', { name: '2 Bilder bereit' })).toBeInTheDocument()
        expect(screen.getByText('Foto zu groß')).toBeInTheDocument()
        fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen (2)' }))
        expect(u.hochladen).toHaveBeenCalledTimes(1)
        fireEvent.click(screen.getAllByRole('button', { name: 'Bild entfernen' })[1])
        expect(u.entfernen).toHaveBeenCalledWith(1)
    })

    it('zeigt den Fortschritt und sperrt Schließen beim Hochladen', () => {
        render(<FotoUploadSheet upload={upload({ fotos: [foto('a.jpg')], laeuft: true, fortschritt: { nummer: 2, gesamt: 4 } })} />)
        expect(screen.getByRole('status')).toHaveTextContent('Foto 2 von 4 wird hochgeladen')
        const leiste = screen.getByRole('status').querySelector('[style]') as HTMLElement
        expect(leiste.style.width).toBe('25%')
        expect(leiste).toHaveClass('motion-safe:transition-[width]')
        expect(leiste.className).not.toMatch(/transition-all/)
        expect(screen.getByRole('button', { name: 'Schließen' })).toBeDisabled()
        expect(screen.getByRole('button', { name: 'Abbrechen' })).toBeDisabled()
    })

    it('Abbrechen und X schließen', () => {
        const u = upload()
        render(<FotoUploadSheet upload={u} />)
        fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }))
        fireEvent.click(screen.getByRole('button', { name: 'Schließen' }))
        expect(u.schliessen).toHaveBeenCalledTimes(2)
    })
})
