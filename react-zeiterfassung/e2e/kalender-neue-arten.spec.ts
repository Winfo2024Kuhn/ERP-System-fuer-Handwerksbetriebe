import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'

/**
 * Kalender PR B auf dem Handy: Antwortfristen zu Website-Anfragen (pink, erledigt
 * durchgestrichen) und Geburtstage (Name und Firma, ohne Alter). /api gestubbt, Dummy-Daten.
 */

const HEUTE = new Date(2026, 11, 14, 10, 0, 0)

const basis = {
    beschreibung: null, startZeit: null, endeZeit: null, ganztaegig: true, farbe: null,
    projektId: null, projektName: null, kundeId: null, kundeName: null, lieferantId: null, lieferantName: null,
    erstellerId: null, erstellerName: null, teilnehmer: [],
}
const eintraege = [
    // Erledigt und schon ins Projekt übernommen: keine anfrageId mehr. Steht bewusst zuerst,
    // damit die Sortierung „erledigt nach unten“ sichtbar wird.
    { ...basis, id: 22, titel: 'Antwort an Erika Musterfrau', datum: '2026-12-17', art: 'ANFRAGE_FRIST', erledigtAm: '2026-12-15T10:12:00', anfrageId: null, anfrageBetreff: 'Carport Musterweg', kundeName: 'Erika Musterfrau', anfrageEingangAm: '2026-12-10' },
    { ...basis, id: 21, titel: 'Antwort an Max Mustermann', datum: '2026-12-17', art: 'ANFRAGE_FRIST', erledigtAm: null, anfrageId: 42, anfrageBetreff: 'Geländer Mustermann', kundeName: 'Max Mustermann', anfrageEingangAm: '2026-12-14' },
]
const geburtstage = [
    { datum: '2026-12-17', art: 'KUNDE', name: 'Max Mustermann', firma: 'Muster GmbH', mitarbeiterId: null, kundeId: 7, lieferantId: null },
]

async function vorbereiten(page: Page, anfragen: string[]) {
    await page.clock.setFixedTime(HEUTE)
    await page.addInitScript(() => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann' }))
    })
    await page.route('**/api/**', route => {
        const url = new URL(route.request().url())
        anfragen.push(url.pathname + url.search)
        if (url.pathname.endsWith('/api/kalender/mobile')) {
            return route.fulfill({ json: url.searchParams.get('monat') === '12' ? eintraege : [] })
        }
        if (url.pathname.endsWith('/api/kalender/mobile/geburtstage')) {
            const von = url.searchParams.get('von') ?? ''
            const bis = url.searchParams.get('bis') ?? ''
            return route.fulfill({ json: geburtstage.filter(g => g.datum >= von && g.datum <= bis) })
        }
        if (url.pathname.endsWith('/api/abwesenheit/team')) return route.fulfill({ json: [] })
        if (url.pathname.endsWith('/api/zeiterfassung/feiertage')) return route.fulfill({ json: [] })
        return route.fulfill({ json: {} })
    })
}

test('Geburtstag und Antwortfristen: Legende, Tages-Sheet und Details', async ({ page }, testInfo) => {
    const anfragen: string[] = []
    await vorbereiten(page, anfragen)
    await page.goto('kalender')
    await expect(page.getByRole('heading', { name: 'Dezember 2026' })).toBeVisible()
    const legende = page.getByRole('list', { name: 'Legende' })
    await expect(legende.getByText('Website-Anfrage')).toBeVisible()
    await expect(legende.getByText('Geburtstag')).toBeVisible()
    await designPruefung(page, testInfo, 'kalender-neue-arten-monat', { primaerAktion: page.getByRole('button', { name: 'Heute' }) })

    await page.getByRole('button', { name: /Donnerstag, 17\. Dezember 2026, 3 Einträge/ }).click()
    const sheet = page.getByRole('dialog')
    await expect(sheet.getByText('Geburtstag Max Mustermann')).toBeVisible()
    await expect(sheet.getByText('Antwort an Erika Musterfrau')).toHaveClass(/line-through/)
    await expect(sheet.getByText('Erledigt', { exact: true })).toBeVisible()
    // Erledigte Fristen stehen am Ende des Tages.
    const titel = await sheet.getByText(/^Antwort an /).allTextContents()
    expect(titel).toEqual(['Antwort an Max Mustermann', 'Antwort an Erika Musterfrau'])
    await designPruefung(page, testInfo, 'kalender-neue-arten-sheet', { primaerAktion: sheet.getByRole('button', { name: 'Schließen' }) })

    await sheet.getByText('Antwort an Max Mustermann').click()
    await expect(page.getByRole('heading', { level: 1, name: 'Website-Anfrage' })).toBeVisible()
    await expect(page.getByText('Noch offen')).toBeVisible()
    await expect(page.getByText('Eingegangen am')).toBeVisible()
    await expect(page.getByText('14.12.2026')).toBeVisible()
    await expect(page.getByText('Geländer Mustermann')).toBeVisible()
    await designPruefung(page, testInfo, 'kalender-neue-arten-frist', { primaerAktion: page.getByRole('button', { name: /Anfrage öffnen/ }) })
    await page.getByRole('button', { name: /Anfrage öffnen/ }).click()
    await expect(page).toHaveURL(/\/zeiterfassung\/anfragen\?id=42$/)

    await page.goBack()
    await page.getByRole('button', { name: 'Zurück zum Kalender' }).click()
    await page.getByRole('dialog').getByText('Geburtstag Max Mustermann').click()
    await expect(page.getByRole('heading', { level: 1, name: 'Geburtstag' })).toBeVisible()
    await expect(page.getByText('Muster GmbH')).toBeVisible()
    await page.getByRole('button', { name: 'Zurück zum Kalender' }).click()

    // Ins Projekt übernommen: kein Anfrage-Link mehr.
    await page.getByRole('dialog').getByText('Antwort an Erika Musterfrau').click()
    await expect(page.getByText('Erledigt am 15.12.2026')).toBeVisible()
    await expect(page.getByRole('button', { name: /Anfrage öffnen/ })).toHaveCount(0)
    await page.getByRole('button', { name: 'Zurück zum Kalender' }).click()
    await page.getByRole('dialog').getByText('Geburtstag Max Mustermann').click()
    await designPruefung(page, testInfo, 'kalender-neue-arten-geburtstag', { primaerAktion: page.getByRole('button', { name: 'Zurück zum Kalender' }) })

    // Der Anmelde-Code steht nie in einer Adresse.
    expect(anfragen.some(a => a.includes('test-token'))).toBe(false)
    expect(anfragen).toContain('/api/kalender/mobile/geburtstage?von=2026-12-01&bis=2026-12-31')
})
