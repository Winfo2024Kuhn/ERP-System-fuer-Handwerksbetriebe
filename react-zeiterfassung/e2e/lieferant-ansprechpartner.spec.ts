import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'

/**
 * Handy-App: Die Lieferanten-Ansicht zeigt die Ansprechpartner mit Aufgabe und
 * Knöpfen zum Anrufen/Mailen (nur Anzeige). Dummy-Daten (DSGVO).
 */

const LANGER_NAME = 'Maximilian_Mustermann_Aussendienstbeauftragter_Sued'

const lieferanten = [
    {
        id: 31,
        lieferantenname: 'Muster Stahlhandel',
        ort: 'Würzburg',
        telefon: '0931 654321',
        ansprechpartner: [
            { id: 1, name: 'Max Mustermann', aufgabe: 'Außendienst', telefon: null, mobiltelefon: '0171 1234567', email: 'max@muster-stahl.example' },
            { id: 2, name: 'Erika Musterfrau', aufgabe: 'Innendienst', telefon: '0931 654321-12', mobiltelefon: null, email: null },
            { id: 3, name: LANGER_NAME, aufgabe: 'Buchhaltung und Mahnwesen für alle Niederlassungen', telefon: '0931 ', mobiltelefon: null, email: 'buchhaltung.niederlassungen@muster-stahl.example' },
        ],
    },
    {
        id: 32,
        lieferantenname: 'Musterbau Beschläge GmbH',
        aliasName: 'Beschlag-Muster',
        strasse: 'Musterstraße 1',
        plz: '97070',
        ort: 'Würzburg',
        telefon: '0931 123456',
        mobiltelefon: '0171 7654321',
        eigeneKundennummer: 'K-4711',
        ansprechpartner: [],
    },
]

async function richteAppEin(page: Page) {
    await page.addInitScript(() => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann' }))
    })
    await page.route('**/api/**', route => {
        const url = new URL(route.request().url())
        if (url.pathname === '/api/zeiterfassung/lieferanten') {
            const suche = url.searchParams.get('search')?.toLowerCase()
            const treffer = suche ? lieferanten.filter(l => l.lieferantenname.toLowerCase().includes(suche)) : lieferanten
            return route.fulfill({ json: treffer })
        }
        return route.fulfill({ json: [] })
    })
}

test('Lieferant zeigt Ansprechpartner mit Anruf- und Mail-Knöpfen', async ({ page }, testInfo) => {
    await richteAppEin(page)
    await page.goto('lieferanten?id=31')

    const karte = page.getByRole('region', { name: 'Ansprechpartner' })
    await expect(karte).toBeVisible()
    const max = karte.getByRole('listitem', { name: 'Max Mustermann' })
    await expect(max).toContainText('Außendienst')
    const handy = max.getByRole('link', { name: 'Max Mustermann anrufen: Handy 0171 1234567' })
    await expect(handy).toHaveAttribute('href', 'tel:0171 1234567')
    const hoehe = (await handy.boundingBox())?.height ?? 0
    expect(hoehe, 'Tippfläche mindestens 44 px').toBeGreaterThanOrEqual(44)
    await expect(max.getByRole('link', { name: /E-Mail an Max Mustermann/ })).toHaveAttribute('href', 'mailto:max@muster-stahl.example')
    // Reine Vorwahl ist keine Nummer.
    await expect(karte.getByRole('listitem', { name: LANGER_NAME }).getByRole('link', { name: /anrufen/ })).toHaveCount(0)

    await karte.scrollIntoViewIfNeeded()
    await designPruefung(page, testInfo, 'lieferant-ansprechpartner-handy')
})

test('Lieferant suchen, öffnen und Nummer wählen', async ({ page }, testInfo) => {
    await richteAppEin(page)
    await page.goto('lieferanten')

    const eintrag = page.getByRole('button', { name: /Musterbau Beschläge GmbH/ })
    await expect(eintrag).toBeVisible()
    await expect(page.getByRole('button', { name: /Muster Stahlhandel/ })).toBeVisible()
    await designPruefung(page, testInfo, 'lieferanten-liste-handy')

    await page.getByPlaceholder('Name oder zweiter Name...').fill('Beschl')
    await expect(page.getByRole('button', { name: /Muster Stahlhandel/ })).toBeHidden()

    await eintrag.click()
    await expect(page).toHaveURL(/lieferanten\?id=32/)
    await expect(page.getByRole('heading', { name: 'Musterbau Beschläge GmbH' })).toBeVisible()
    await expect(page.getByText('Kd.-Nr. K-4711')).toBeVisible()
    await expect(page.getByRole('button', { name: /Lieferscheine/ })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Navigation' })).toBeVisible()
    await expect(page.getByText('Musterstraße 1')).toBeVisible()
    await designPruefung(page, testInfo, 'lieferant-detail-handy')

    // Zwei Nummern: erst auswählen, dann anrufen.
    await page.getByRole('button', { name: /2 Nummern verfügbar/ }).click()
    const sheet = page.getByRole('dialog', { name: 'Nummer wählen' })
    await expect(sheet.getByRole('link', { name: /Festnetz.*0931 123456/ })).toHaveAttribute('href', 'tel:0931 123456')
    const mobil = sheet.getByRole('link', { name: /Mobil.*0171 7654321/ })
    await expect(mobil).toHaveAttribute('href', 'tel:0171 7654321')
    expect((await mobil.boundingBox())?.height ?? 0, 'Tippfläche mindestens 44 px').toBeGreaterThanOrEqual(44)
    await designPruefung(page, testInfo, 'lieferant-nummer-waehlen-handy')

    await sheet.getByRole('button', { name: 'Abbrechen' }).click()
    await expect(sheet).toBeHidden()

    await page.getByRole('button', { name: 'Zurück' }).click()
    await expect(eintrag).toBeVisible()
})
