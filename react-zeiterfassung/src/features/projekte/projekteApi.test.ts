import { afterEach, describe, expect, it, vi } from 'vitest'
import { OfflineService } from '../../services/OfflineService'
import { ladeProjekt, ladeProjektBilder, ladeProjekte, projektFotoAdresse } from './projekteApi'

vi.mock('../../services/OfflineService', () => ({
    OfflineService: { getProjekte: vi.fn(), searchProjekte: vi.fn() },
}))

const offen = { id: 1, name: 'Musterhaus', projektNummer: 'P-1', kundenName: 'Max Mustermann', abgeschlossen: false }
const fertig = { id: 2, name: 'Alt', projektNummer: 'P-2', kundenName: 'Max Mustermann', abgeschlossen: true }

afterEach(() => { vi.clearAllMocks(); vi.unstubAllGlobals() })

describe('ladeProjekte', () => {
    it('ohne Suche alle offenen Projekte aus dem Zwischenspeicher', async () => {
        vi.mocked(OfflineService.getProjekte).mockResolvedValue([offen, fertig])
        expect(await ladeProjekte('')).toEqual([offen])
        expect(OfflineService.searchProjekte).not.toHaveBeenCalled()
    })

    it('mit Suche die offenen Treffer vom Server', async () => {
        vi.mocked(OfflineService.searchProjekte).mockResolvedValue([fertig, offen])
        expect(await ladeProjekte('Muster')).toEqual([offen])
        expect(OfflineService.searchProjekte).toHaveBeenCalledWith('Muster')
    })
})

describe('ladeProjekt', () => {
    it('lädt ein Projekt direkt', async () => {
        const abruf = vi.fn().mockResolvedValue(new Response(JSON.stringify(fertig)))
        vi.stubGlobal('fetch', abruf)
        expect(await ladeProjekt(2)).toEqual(fertig)
        expect(abruf).toHaveBeenCalledWith('/api/zeiterfassung/projekte/2')
    })

    it('liefert null, wenn es das Projekt nicht gibt oder das Netz fehlt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 404 })))
        expect(await ladeProjekt(9)).toBeNull()
        vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')))
        expect(await ladeProjekt(9)).toBeNull()
    })
})

describe('ladeProjektBilder', () => {
    it('lädt die Bilder des Projekts', async () => {
        const bilder = [{ id: 1, name: 'dach.jpg', url: '/b/1' }]
        const abruf = vi.fn().mockResolvedValue(new Response(JSON.stringify(bilder)))
        vi.stubGlobal('fetch', abruf)
        expect(await ladeProjektBilder(1)).toEqual(bilder)
        expect(abruf).toHaveBeenCalledWith('/api/zeiterfassung/projekte/1/bilder')
    })

    it('eine leere Antwort ergibt keine Bilder', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('null')))
        expect(await ladeProjektBilder(1)).toEqual([])
    })

    it('wirft bei einem Serverfehler, damit die Seite ihn meldet', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 500 })))
        await expect(ladeProjektBilder(1)).rejects.toThrow()
    })
})

it('Fotos gehen an die Dokumente des Projekts', () => {
    expect(projektFotoAdresse(7)).toBe('/api/projekte/7/dokumente?gruppe=BILDER')
})
