import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { oeffneGeschuetzteDatei } from './dateiOeffnen'

describe('oeffneGeschuetzteDatei', () => {
    const fenster = { location: { href: '' }, close: vi.fn() }

    beforeEach(() => {
        fenster.location.href = ''
        vi.spyOn(window, 'open').mockReturnValue(fenster as unknown as Window)
        URL.createObjectURL = vi.fn(() => 'blob:datei-1')
        URL.revokeObjectURL = vi.fn()
    })

    afterEach(() => {
        vi.restoreAllMocks()
        fenster.close.mockReset()
    })

    it('lädt die Datei per fetch (Code im Header) und zeigt sie im vorab geöffneten Fenster', async () => {
        const senden = vi.fn<typeof fetch>().mockResolvedValue(new Response('%PDF'))

        await oeffneGeschuetzteDatei('/api/lieferanten/1/dokumente/2/download', senden)

        expect(window.open).toHaveBeenCalledWith('', '_blank')
        expect(senden).toHaveBeenCalledWith('/api/lieferanten/1/dokumente/2/download')
        expect(fenster.location.href).toBe('blob:datei-1')
    })

    it('schließt das Fenster und meldet einen Fehler, wenn der Server ablehnt', async () => {
        const senden = vi.fn<typeof fetch>().mockResolvedValue(new Response('', { status: 401 }))

        await expect(oeffneGeschuetzteDatei('/api/x', senden)).rejects.toThrow('Datei konnte nicht geöffnet werden.')
        expect(fenster.close).toHaveBeenCalled()
    })

    it('öffnet die Datei im selben Fenster, wenn der Browser kein neues Fenster erlaubt', async () => {
        vi.mocked(window.open).mockReturnValue(null)
        const zuweisen = vi.fn()
        const senden = vi.fn<typeof fetch>().mockResolvedValue(new Response('x'))

        await oeffneGeschuetzteDatei('/api/x', senden, zuweisen)

        expect(zuweisen).toHaveBeenCalledWith('blob:datei-1')
    })
})
