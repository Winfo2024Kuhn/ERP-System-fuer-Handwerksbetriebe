import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { adresseZeile, kartenZiel, openExternalMap } from './karte'

const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15'
const ANDROID = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36'
const DESKTOP = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36'

describe('adresseZeile', () => {
    it('setzt Straße, PLZ und Ort mit Leerzeichen zusammen', () => {
        expect(adresseZeile('Musterstraße 1', '97070', 'Würzburg')).toBe('Musterstraße 1 97070 Würzburg')
    })

    it('lässt fehlende Teile weg und schneidet Ränder ab', () => {
        expect(adresseZeile(undefined, '97070', 'Würzburg')).toBe('97070 Würzburg')
        expect(adresseZeile('Musterstraße 1', null, undefined)).toBe('Musterstraße 1')
    })

    it('ergibt einen leeren Text ohne Adresse', () => {
        expect(adresseZeile(undefined, undefined, undefined)).toBe('')
    })
})

describe('kartenZiel', () => {
    it('iPhone: erst Google Maps, sonst Apple Karten', () => {
        expect(kartenZiel('Musterstraße 1 Würzburg', false, IPHONE)).toEqual({
            art: 'ios',
            zuerst: 'comgooglemaps://?q=Musterstra%C3%9Fe%201%20W%C3%BCrzburg',
            ersatz: 'maps://?q=Musterstra%C3%9Fe%201%20W%C3%BCrzburg',
        })
    })

    it('iPhone mit Navigation nutzt das Ziel (daddr)', () => {
        expect(kartenZiel('Würzburg', true, IPHONE)).toEqual({
            art: 'ios',
            zuerst: 'comgooglemaps://?daddr=W%C3%BCrzburg',
            ersatz: 'maps://?daddr=W%C3%BCrzburg',
        })
    })

    it('Android öffnet die Karten-App über geo:', () => {
        expect(kartenZiel('Würzburg', false, ANDROID)).toEqual({ art: 'app', url: 'geo:0,0?q=W%C3%BCrzburg' })
        expect(kartenZiel('Würzburg', true, ANDROID)).toEqual({ art: 'app', url: 'geo:0,0?q=W%C3%BCrzburg' })
    })

    it('sonst Google Maps im Browser: Suche oder Route', () => {
        expect(kartenZiel('Würzburg', false, DESKTOP)).toEqual({
            art: 'web',
            url: 'https://www.google.com/maps/search/?api=1&query=W%C3%BCrzburg',
        })
        expect(kartenZiel('Würzburg', true, DESKTOP)).toEqual({
            art: 'web',
            url: 'https://www.google.com/maps/dir/?api=1&destination=W%C3%BCrzburg',
        })
    })

    it('kodiert Sonderzeichen, damit keine Parameter eingeschleust werden', () => {
        const ziel = kartenZiel('A&b=c#d', false, DESKTOP)
        expect(ziel).toEqual({ art: 'web', url: 'https://www.google.com/maps/search/?api=1&query=A%26b%3Dc%23d' })
    })
})

describe('openExternalMap', () => {
    let navigiere: ReturnType<typeof vi.fn<(url: string) => void>>
    let uaSpy: ReturnType<typeof vi.spyOn>

    beforeEach(() => {
        vi.useFakeTimers()
        navigiere = vi.fn<(url: string) => void>()
        uaSpy = vi.spyOn(window.navigator, 'userAgent', 'get')
    })

    afterEach(() => {
        vi.useRealTimers()
        vi.restoreAllMocks()
    })

    it('macht ohne Adresse nichts', () => {
        uaSpy.mockReturnValue(DESKTOP)
        const open = vi.spyOn(window, 'open').mockImplementation(() => null)
        openExternalMap('   ', false, navigiere)
        expect(open).not.toHaveBeenCalled()
        expect(navigiere).not.toHaveBeenCalled()
    })

    it('iPhone: fällt nach 1,2 s auf Apple Karten zurück, wenn Google Maps fehlt', () => {
        uaSpy.mockReturnValue(IPHONE)
        openExternalMap('Würzburg', false, navigiere)
        expect(navigiere).toHaveBeenCalledWith('comgooglemaps://?q=W%C3%BCrzburg')
        vi.advanceTimersByTime(1200)
        expect(navigiere).toHaveBeenLastCalledWith('maps://?q=W%C3%BCrzburg')
        expect(navigiere).toHaveBeenCalledTimes(2)
    })

    it('iPhone: kein Rückfall, wenn Google Maps die Seite verdeckt hat', () => {
        uaSpy.mockReturnValue(IPHONE)
        const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
        openExternalMap('Würzburg', true, navigiere)
        hidden.mockReturnValue(true)
        document.dispatchEvent(new Event('visibilitychange'))
        vi.advanceTimersByTime(1200)
        expect(navigiere).toHaveBeenCalledTimes(1)
        expect(navigiere).toHaveBeenCalledWith('comgooglemaps://?daddr=W%C3%BCrzburg')
    })

    it('Android springt direkt in die Karten-App', () => {
        uaSpy.mockReturnValue(ANDROID)
        openExternalMap('Würzburg', false, navigiere)
        expect(navigiere).toHaveBeenCalledWith('geo:0,0?q=W%C3%BCrzburg')
    })

    it('sonst öffnet Google Maps in einem neuen Tab', () => {
        uaSpy.mockReturnValue(DESKTOP)
        const open = vi.spyOn(window, 'open').mockImplementation(() => null)
        openExternalMap('Würzburg', true, navigiere)
        expect(open).toHaveBeenCalledWith('https://www.google.com/maps/dir/?api=1&destination=W%C3%BCrzburg', '_blank', 'noopener')
        expect(navigiere).not.toHaveBeenCalled()
    })
})
