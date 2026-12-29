import { afterEach, describe, expect, it, vi } from 'vitest'
import { anleitungFuerGeraet, istInstallierteApp } from './geraet'

const IPHONE = 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Mobile/15E148 Safari/604.1'
const IPAD_ALS_MAC = 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.5 Safari/605.1.15'
const PIXEL = 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36'
const WINDOWS = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36'

describe('anleitungFuerGeraet', () => {
    it.each([
        ['iPhone', IPHONE, 'iphone'],
        ['iPad mit Mac-Kennung', IPAD_ALS_MAC, 'iphone'],
        ['Android-Handy', PIXEL, 'android'],
        ['unbekanntes Gerät', WINDOWS, 'iphone'],
        ['leere Kennung', '', 'iphone'],
    ])('%s', (_name, kennung, erwartet) => {
        expect(anleitungFuerGeraet(kennung)).toBe(erwartet)
    })
})

describe('istInstallierteApp', () => {
    afterEach(() => {
        vi.restoreAllMocks()
        Reflect.deleteProperty(window.navigator, 'standalone')
    })

    it('ist im normalen Browser falsch', () => {
        expect(istInstallierteApp()).toBe(false)
    })

    it('erkennt die abgelegte App am Anzeigemodus', () => {
        vi.spyOn(window, 'matchMedia').mockImplementation(query => (
            { matches: query === '(display-mode: standalone)' } as MediaQueryList
        ))
        expect(istInstallierteApp()).toBe(true)
    })

    it('erkennt die abgelegte App auf älteren iPhones an navigator.standalone', () => {
        Object.defineProperty(window.navigator, 'standalone', { value: true, configurable: true })
        expect(istInstallierteApp()).toBe(true)
    })
})
