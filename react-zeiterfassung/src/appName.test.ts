import { describe, expect, it } from 'vitest'
import indexHtml from '../index.html?raw'
import offlineHtml from '../public/offline.html?raw'
import manifestText from '../public/manifest.json?raw'
import viteConfig from '../vite.config.ts?raw'

const manifest = JSON.parse(manifestText)
const seite = new DOMParser().parseFromString(indexHtml, 'text/html')

describe('App-Name der Handy-App', () => {
  it('heißt im Browser-Tab und auf dem iPhone „Handwerkerprogramm“', () => {
    expect(seite.title).toBe('Handwerkerprogramm')
    expect(seite.querySelector('meta[name="apple-mobile-web-app-title"]')?.getAttribute('content')).toBe('Handwerkerprogramm')
  })

  it('heißt installiert „Handwerkerprogramm“', () => {
    expect(manifest.name).toBe('Handwerkerprogramm')
    expect(manifest.short_name).toBe('Handwerkerprogramm')
  })

  it('nennt den Namen auch auf der Offline-Seite', () => {
    expect(offlineHtml).toContain('Handwerkerprogramm')
    expect(offlineHtml).not.toContain('Zeiterfassung App')
  })

  it('bleibt für installierte Handys dieselbe App', () => {
    expect(manifest.start_url).toBe('/zeiterfassung/')
    expect(manifest.scope).toBe('/zeiterfassung/')
    expect(manifest).not.toHaveProperty('id')
  })

  it('hat nur ein Manifest: public/manifest.json, keins aus dem PWA-Plugin', () => {
    expect(seite.querySelectorAll('link[rel="manifest"]')).toHaveLength(1)
    expect(seite.querySelector('link[rel="manifest"]')?.getAttribute('href')).toBe('./manifest.json')
    expect(viteConfig).toMatch(/manifest: false/)
  })
})
