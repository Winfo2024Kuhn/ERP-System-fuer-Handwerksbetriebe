import { afterEach, describe, expect, it, vi } from 'vitest'
import { anfrageFotoAdresse, ladeAnfrage, ladeAnfrageBilder, ladeAnfragen } from './anfragenApi'

const antwort = (daten: unknown, status = 200) => new Response(JSON.stringify(daten), { status })

afterEach(() => vi.unstubAllGlobals())

describe('ladeAnfragen', () => {
    it('lädt die offenen Anfragen', async () => {
        const abruf = vi.fn().mockResolvedValue(antwort([{ id: 1, bauvorhaben: 'Vordach' }, { id: 2, bauvorhaben: 'Alt', abgeschlossen: true }]))
        vi.stubGlobal('fetch', abruf)
        expect((await ladeAnfragen('')).map(a => a.id)).toEqual([1])
        expect(abruf).toHaveBeenCalledWith('/api/anfragen?size=15')
    })

    it('wirft bei einem Serverfehler, damit die Liste ihn meldet', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({}, 500)))
        await expect(ladeAnfragen('Muster')).rejects.toThrow()
    })
})

describe('ladeAnfrage', () => {
    it('lädt eine Anfrage direkt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({ id: 9, bauvorhaben: 'Erledigt', abgeschlossen: true })))
        expect((await ladeAnfrage(9))?.bauvorhaben).toBe('Erledigt')
    })

    it('liefert null, wenn es sie nicht gibt oder das Netz fehlt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({}, 404)))
        expect(await ladeAnfrage(9)).toBeNull()
        vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')))
        expect(await ladeAnfrage(9)).toBeNull()
    })
})

describe('ladeAnfrageBilder', () => {
    it('lädt die Bilder aus den Dokumenten der Anfrage', async () => {
        const abruf = vi.fn().mockResolvedValue(antwort([{ id: 3, originalDateiname: 'vordach.jpg', url: '/d/3' }]))
        vi.stubGlobal('fetch', abruf)
        expect(await ladeAnfrageBilder(11)).toEqual([{ id: 3, name: 'vordach.jpg', url: '/d/3', thumbnailUrl: '/d/3/thumbnail' }])
        expect(abruf).toHaveBeenCalledWith('/api/anfragen/11/dokumente?gruppe=BILDER')
    })

    it('wirft bei einem Serverfehler', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue(antwort({}, 500)))
        await expect(ladeAnfrageBilder(11)).rejects.toThrow()
    })
})

it('Fotos gehen an die Dokumente der Anfrage', () => {
    expect(anfrageFotoAdresse(7)).toBe('/api/anfragen/7/dokumente?gruppe=BILDER')
})
