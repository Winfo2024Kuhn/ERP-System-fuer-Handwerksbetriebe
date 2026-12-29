import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'
import { meldungenSchliessen } from './hilfen/meldungen'

// Anmeldeseite der Handy-App samt Anleitung „Als App aufs Handy legen“. Nur erfundene Daten (DSGVO).

const kamera = (page: Page) => page.getByRole('button', { name: /Kamera öffnen/ })

async function oeffneAnleitung(page: Page) {
    await page.getByRole('button', { name: /Als App aufs Handy legen/ }).click()
    const anleitung = page.getByRole('dialog', { name: 'Als App aufs Handy legen' })
    await expect(anleitung).toBeVisible()
    return anleitung
}

test.beforeEach(async ({ page }) => {
    await page.route('**/api/**', route => route.fulfill({ status: 401, json: {} }))
})

test('Startzustand zeigt das App-Symbol, die Anmeldung und den Weg zum QR-Code', async ({ page }, testInfo) => {
    await page.goto('./')
    await expect(page.getByRole('heading', { level: 1, name: 'Handwerkerprogramm' })).toBeVisible()
    const symbol = page.locator('header img')
    await expect.poll(() => symbol.evaluate((bild: HTMLImageElement) => bild.naturalWidth)).toBeGreaterThan(0)
    await designPruefung(page, testInfo, 'anmeldung-start', { primaerAktion: kamera(page) })
})

test('Fehler nach falschem Code: Meldung, Eingabe und „Anmelden“ bleiben stehen', async ({ page }, testInfo) => {
    await page.goto('./')
    await page.getByRole('button', { name: 'Code von Hand eingeben' }).click()
    await page.getByLabel('Persönlicher Anmelde-Code').fill('falscher-code')
    const anmelden = page.getByRole('button', { name: 'Anmelden', exact: true })
    await anmelden.click()
    await expect(page.getByLabel('Persönlicher Anmelde-Code')).toHaveValue('falscher-code')
    // Der Toast sagt dasselbe; danach muss die Meldung auf der Seite stehen bleiben.
    await expect(page.getByText(/Code ungültig/).first()).toBeVisible()
    await meldungenSchliessen(page)
    await expect(page.getByText(/Code ungültig/)).toHaveCount(1)
    await designPruefung(page, testInfo, 'anmeldung-fehler', { primaerAktion: anmelden })
})

test('Kleines Handy: oben nichts abgeschnitten, bis zum letzten Schritt scrollbar', async ({ page }, testInfo) => {
    await page.setViewportSize({ width: 375, height: 667 })
    await page.goto('./')
    await expect(kamera(page)).toBeInViewport({ ratio: 1 })
    // 77 px hoch ist das App-Symbol über der Überschrift: Es muss ganz auf den Bildschirm passen.
    expect((await page.getByRole('heading', { level: 1 }).boundingBox())!.y).toBeGreaterThanOrEqual(77)
    expect((await kamera(page).boundingBox())!.height).toBeLessThanOrEqual(56) // Beschriftung einzeilig
    await designPruefung(page, testInfo, 'anmeldung-klein', { primaerAktion: kamera(page) })
    const letzterSchritt = page.getByText('Halte dein Handy auf den QR-Code')
    await letzterSchritt.scrollIntoViewIfNeeded()
    await expect(letzterSchritt).toBeInViewport({ ratio: 1 })
})

test('Anleitung iPhone ist vorgewählt und auf kleinem Bildschirm bis zum Ende scrollbar', async ({ page }, testInfo) => {
    await page.setViewportSize({ width: 375, height: 667 })
    await page.goto('./')
    const anleitung = await oeffneAnleitung(page)
    await expect(anleitung.getByRole('button', { name: 'iPhone' })).toHaveAttribute('aria-pressed', 'true')
    await designPruefung(page, testInfo, 'anleitung-iphone-klein')
    const letzterSchritt = anleitung.getByText('Bist du dort nicht angemeldet, scanne deinen QR-Code.')
    await letzterSchritt.scrollIntoViewIfNeeded()
    await expect(letzterSchritt).toBeInViewport({ ratio: 1 })
})

test('Anleitung Android per Umschalter', async ({ page }, testInfo) => {
    await page.goto('./')
    const anleitung = await oeffneAnleitung(page)
    await anleitung.getByRole('button', { name: 'Android' }).click()
    await expect(anleitung.getByText('Diese Seite in Chrome öffnen')).toBeVisible()
    await designPruefung(page, testInfo, 'anleitung-android')
})

test('Breiter Bildschirm: Seite und Anleitung stehen schmal in der Mitte', async ({ page }, testInfo) => {
    await page.setViewportSize({ width: 1440, height: 900 })
    await page.goto('./')
    await expect(kamera(page)).toBeVisible()
    await designPruefung(page, testInfo, 'anmeldung-breit', { primaerAktion: kamera(page) })
    const anleitung = await oeffneAnleitung(page)
    await designPruefung(page, testInfo, 'anleitung-iphone-breit')
    const kasten = (await anleitung.boundingBox())!
    expect(kasten.width).toBeLessThanOrEqual(448)
    expect(Math.abs(kasten.x + kasten.width / 2 - 720)).toBeLessThanOrEqual(1)
})
