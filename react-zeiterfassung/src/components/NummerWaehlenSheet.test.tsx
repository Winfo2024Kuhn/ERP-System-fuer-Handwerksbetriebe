import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { NummerWaehlenSheet } from './NummerWaehlenSheet'

// jsdom kann tel:-Links nicht öffnen; der Klick soll nur geprüft werden, nicht navigieren.
// Klicks per fireEvent: vaul hängt Drag-Logik (setPointerCapture) an Pointer-Events, die jsdom nicht hat.
function ohneNavigation(e: MouseEvent) {
    if ((e.target as HTMLElement).closest('a[href^="tel:"]')) e.preventDefault()
}

describe('NummerWaehlenSheet', () => {
    beforeEach(() => document.addEventListener('click', ohneNavigation))
    afterEach(() => document.removeEventListener('click', ohneNavigation))

    it('ist geschlossen unsichtbar', () => {
        render(<NummerWaehlenSheet offen={false} onOffenChange={() => {}} festnetz="0931 123456" mobil="0171 7654321" />)
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    })

    it('zeigt Festnetz und Mobil als Anruf-Links und schließt nach der Wahl', async () => {
        const onOffenChange = vi.fn()
        render(<NummerWaehlenSheet offen onOffenChange={onOffenChange} festnetz="0931 123456" mobil="0171 7654321" />)

        const sheet = await screen.findByRole('dialog', { name: 'Nummer wählen' })
        const festnetz = screen.getByRole('link', { name: /Festnetz.*0931 123456/ })
        const mobil = screen.getByRole('link', { name: /Mobil.*0171 7654321/ })
        expect(sheet).toContainElement(festnetz)
        expect(festnetz).toHaveAttribute('href', 'tel:0931 123456')
        expect(mobil).toHaveAttribute('href', 'tel:0171 7654321')

        fireEvent.click(mobil)
        expect(onOffenChange).toHaveBeenCalledWith(false)
    })

    it('zeigt nur die vorhandene Nummer', async () => {
        render(<NummerWaehlenSheet offen onOffenChange={() => {}} mobil="0171 7654321" />)
        await screen.findByRole('dialog', { name: 'Nummer wählen' })
        expect(screen.queryByRole('link', { name: /Festnetz/ })).not.toBeInTheDocument()
        expect(screen.getByRole('link', { name: /Mobil/ })).toBeInTheDocument()
    })

    it('Abbrechen schließt ohne Anruf', async () => {
        const onOffenChange = vi.fn()
        render(<NummerWaehlenSheet offen onOffenChange={onOffenChange} festnetz="0931 123456" mobil="0171 7654321" />)
        fireEvent.click(await screen.findByRole('button', { name: 'Abbrechen' }))
        await waitFor(() => expect(onOffenChange).toHaveBeenCalledWith(false))
    })
})
