import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'

/**
 * Handy-App: Projekte, Anfragen und Kunden – Liste, Detail und Foto-Dialog,
 * so wie ein Handwerker sie bedient. Dummy-Daten (DSGVO).
 */

// Ein winziges, gültiges JPEG als Vorschaubild.
const KLEINES_JPEG = Buffer.from(
    '/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=',
    'base64',
)

const projekte = [
    {
        id: 1, name: 'Musterhaus Treppengeländer', projektNummer: 'P-2026-001', kundenName: 'Max Mustermann',
        kundenOrt: 'Würzburg', kundennummer: 'K-1001', ansprechpartner: 'Erika Musterfrau',
        projektStrasse: 'Musterstraße 12a', projektPlz: '97070', projektOrt: 'Würzburg',
        kundenTelefon: '0931 123456', projektArt: 'PAUSCHAL', abgeschlossen: false,
    },
    { id: 2, name: 'Hoftor Musterweg', projektNummer: 'P-2026-002', kundenName: 'Erika Musterfrau', kundenOrt: 'Kitzingen', projektArt: 'REGIE', abgeschlossen: false },
    { id: 3, name: 'Werkstatt aufräumen', projektNummer: 'P-2026-003', kundenName: 'Eigener Betrieb', projektArt: 'INTERN', abgeschlossen: false },
    { id: 4, name: 'Balkon Nachbesserung', projektNummer: 'P-2026-004', kundenName: 'Max Mustermann', kundenOrt: 'Würzburg', projektArt: 'GARANTIE', abgeschlossen: false },
    { id: 5, name: 'Altes Projekt', projektNummer: 'P-2025-099', kundenName: 'Max Mustermann', abgeschlossen: true },
]

const projektBilder = [
    { id: 1, name: 'dach-1.jpg', url: '/api/test-bild/1', thumbnailUrl: '/api/test-bild/1/thumbnail', uploadDatum: '2026-11-30T10:00:00', uploadedByVorname: 'Max', uploadedByNachname: 'Mustermann' },
    { id: 2, name: 'dach-2.jpg', url: '/api/test-bild/2', uploadDatum: '2026-12-01T10:00:00' },
]

const anfragen = [
    {
        id: 11, bauvorhaben: 'Vordach Musterstraße', kundenName: 'Max Mustermann', kundenOrt: 'Würzburg',
        kundennummer: 'K-1001', kundenAnsprechpartner: 'Erika Musterfrau',
        projektStrasse: 'Musterstraße 12a', projektPlz: '97070', projektOrt: 'Würzburg',
        kundenTelefon: '0931 123456', kundenMobiltelefon: '0151 12345678', abgeschlossen: false,
    },
    { id: 12, bauvorhaben: 'Zaun Musterweg', kundenName: 'Erika Musterfrau', kundenOrt: 'Kitzingen', abgeschlossen: false },
    { id: 13, bauvorhaben: 'Erledigte Anfrage', kundenName: 'Max Mustermann', abgeschlossen: true },
]

const anfrageBilder = [
    { id: 21, originalDateiname: 'vordach-1.jpg', url: '/api/test-bild/21' },
    { id: 22, originalDateiname: 'vordach-2.jpg', url: '/api/test-bild/22', thumbnailUrl: '/api/test-bild/22/klein' },
]

const kunden = [
    {
        id: 31, name: 'Max Mustermann', kundennummer: 'K-1001', ansprechspartner: 'Erika Musterfrau',
        strasse: 'Musterstraße 12a', plz: '97070', ort: 'Würzburg',
        telefon: '0931 123456', email: 'max@mustermann.example',
    },
    { id: 32, name: 'Erika Musterfrau', kundennummer: 'K-1002', ort: 'Kitzingen', mobiltelefon: '0171 9988776' },
]

async function richteAppEin(page: Page) {
    await page.addInitScript(() => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann' }))
    })
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname
        if (pfad.startsWith('/api/test-bild/')) return route.fulfill({ contentType: 'image/jpeg', body: KLEINES_JPEG })
        if (pfad === '/api/zeiterfassung/projekte') return route.fulfill({ json: projekte })
        if (pfad === '/api/zeiterfassung/projekte/1/bilder') return route.fulfill({ json: projektBilder })
        if (pfad === '/api/anfragen') {
            // Serverseitige Suche: q filtert nach Bauvorhaben.
            const q = new URL(route.request().url()).searchParams.get('q')?.toLowerCase()
            return route.fulfill({ json: q ? anfragen.filter(a => a.bauvorhaben.toLowerCase().includes(q)) : anfragen })
        }
        // Anfrage außerhalb der Liste (z. B. Link aus dem Kalender) kommt einzeln.
        if (pfad === '/api/anfragen/77') return route.fulfill({ json: { id: 77, bauvorhaben: 'Geländer Kalenderlink', kundenName: 'Max Mustermann', abgeschlossen: false } })
        if (pfad === '/api/anfragen/88') return route.fulfill({ status: 404, json: {} })
        if (pfad === '/api/anfragen/11/dokumente') return route.fulfill({ json: anfrageBilder })
        if (pfad === '/api/kunden') return route.fulfill({ json: { kunden } })
        return route.fulfill({ json: [] })
    })
}

/** Scrollt den Inhaltsbereich ans Ende, damit der untere Teil der Detailansicht aufs Bild kommt. */
async function nachUntenScrollen(page: Page) {
    await page.locator('div.flex-1.overflow-y-auto').first().evaluate(el => { el.scrollTop = el.scrollHeight })
}

test('Projekte: Liste mit Projektart, Detail mit Bildern, Kontakt und Foto-Dialog', async ({ page }, testInfo) => {
    await richteAppEin(page)
    await page.goto('projekte')

    // Abgeschlossene Projekte erscheinen nicht, jede Projektart hat ihren Text.
    await expect(page.getByText('Musterhaus Treppengeländer')).toBeVisible()
    await expect(page.getByText('Altes Projekt')).toHaveCount(0)
    // Kopf-Knöpfe und Listenkarten geben nur Farbrückmeldung, keine Zierbewegung.
    const klassen = await page.locator('header button, main button, button').evaluateAll(knoepfe => knoepfe.map(k => k.className).join(' '))
    expect(klassen).not.toMatch(/transition-all|active:scale/)
    for (const art of ['Pauschal', 'Regie', 'Intern', 'Garantie']) {
        await expect(page.getByText(art, { exact: true })).toBeVisible()
    }
    await designPruefung(page, testInfo, 'projekte-liste')

    await page.getByRole('button', { name: /Musterhaus Treppengeländer/ }).tap()
    await expect(page.getByRole('heading', { level: 1, name: 'Musterhaus Treppengeländer' })).toBeVisible()
    await expect(page.getByText('P-2026-001')).toBeVisible()
    await expect(page.getByText('Projektbilder')).toBeVisible()
    await expect(page.getByRole('button', { name: 'dach-1.jpg' })).toBeVisible()
    await expect(page.getByText('M. Mustermann')).toBeVisible()
    await expect(page.getByText('Kundeninformationen')).toBeVisible()
    await expect(page.getByText('K-1001')).toBeVisible()
    await designPruefung(page, testInfo, 'projekte-detail-oben')

    await nachUntenScrollen(page)
    await expect(page.getByText('Musterstraße 12a')).toBeVisible()
    await expect(page.getByRole('button', { name: 'Karte' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Navigation' })).toBeVisible()
    await expect(page.getByRole('link', { name: /Anrufen/ })).toHaveAttribute('href', 'tel:0931 123456')
    await designPruefung(page, testInfo, 'projekte-detail-unten')

    // Bild öffnet die Vollansicht.
    await page.getByRole('button', { name: 'dach-1.jpg' }).tap()
    await expect(page.getByRole('dialog', { name: /dach-1\.jpg|Vollansicht/ })).toBeVisible()
    await page.keyboard.press('Escape')

    await page.goto('projekte?id=1')
    await page.getByRole('button', { name: 'Fotos hinzufügen' }).tap()
    const dialog = page.getByRole('dialog', { name: 'Fotos hochladen' })
    await expect(dialog.getByRole('button', { name: /Foto aufnehmen/ })).toBeVisible()
    await expect(dialog.getByRole('button', { name: /Aus Galerie wählen/ })).toBeVisible()
    expect(await dialog.innerHTML()).not.toMatch(/blue-/)
    await designPruefung(page, testInfo, 'projekte-foto-dialog')
    await dialog.getByRole('button', { name: 'Abbrechen' }).tap()
    await expect(dialog).toHaveCount(0)

    // Bau-Tagebuch führt zu den Notizen des Projekts.
    await page.getByRole('button', { name: /Bau Tagebuch/ }).tap()
    await expect(page).toHaveURL(/\/projekte\/1\/notizen$/)
})

test('Anfragen: Liste, Detail mit Bildern, Adresse, Kunde und Foto-Dialog', async ({ page }, testInfo) => {
    await richteAppEin(page)
    await page.goto('anfragen')

    await expect(page.getByText('Vordach Musterstraße')).toBeVisible()
    await expect(page.getByText('Erledigte Anfrage')).toHaveCount(0)
    await designPruefung(page, testInfo, 'anfragen-liste')

    await page.getByRole('button', { name: /Vordach Musterstraße/ }).tap()
    await expect(page.getByRole('heading', { level: 1, name: 'Vordach Musterstraße' })).toBeVisible()
    await expect(page.getByText('Anfrage-Bilder')).toBeVisible()
    await expect(page.getByRole('button', { name: 'vordach-1.jpg' })).toBeVisible()
    await designPruefung(page, testInfo, 'anfragen-detail-oben')

    // Kundennummer und Ansprechpartner des Kunden kommen aus der Anfrage.
    await expect(page.getByText('K-1001')).toBeVisible()
    await expect(page.getByText('Erika Musterfrau')).toBeVisible()

    await nachUntenScrollen(page)
    await expect(page.getByText('Projektadresse')).toBeVisible()
    await expect(page.getByRole('button', { name: /2 Nummern verfügbar/ })).toBeVisible()
    await designPruefung(page, testInfo, 'anfragen-detail-unten')

    await page.getByRole('button', { name: 'Fotos hinzufügen' }).tap()
    const dialog = page.getByRole('dialog', { name: 'Fotos hochladen' })
    await expect(dialog.getByRole('button', { name: /Aus Galerie wählen/ })).toBeVisible()
    await designPruefung(page, testInfo, 'anfragen-foto-dialog')
    await dialog.getByRole('button', { name: 'Schließen' }).tap()
    await expect(dialog).toHaveCount(0)

    await page.getByRole('button', { name: /Bau Tagebuch/ }).tap()
    await expect(page).toHaveURL(/\/anfragen\/11\/notizen$/)
})

test('Kunden: Liste und Detail mit Anruf, E-Mail und Adresse', async ({ page }, testInfo) => {
    await richteAppEin(page)
    await page.goto('kunden')

    await expect(page.getByText('Erika Musterfrau')).toBeVisible()
    await designPruefung(page, testInfo, 'kunden-liste')

    await page.getByRole('button', { name: /Max Mustermann/ }).tap()
    await expect(page.getByRole('heading', { level: 1, name: 'Max Mustermann' })).toBeVisible()
    await expect(page.getByText('Nr. K-1001')).toBeVisible()
    await expect(page.getByText('max@mustermann.example')).toBeVisible()
    await expect(page.getByRole('link', { name: /Schreiben/ })).toHaveAttribute('href', 'mailto:max@mustermann.example')
    await expect(page.getByRole('button', { name: 'Navigation' })).toBeVisible()
    await designPruefung(page, testInfo, 'kunden-detail')
})

test('Anfragen: Suche ab zwei Zeichen filtert, Leeren zeigt wieder alle', async ({ page }) => {
    await richteAppEin(page)
    await page.goto('anfragen')
    await expect(page.getByText('Vordach Musterstraße')).toBeVisible()

    const suche = page.getByRole('textbox', { name: 'Anfrage suchen' })
    await suche.fill('Za')
    await expect(page.getByText('Vordach Musterstraße')).toHaveCount(0)
    await expect(page.getByText('Zaun Musterweg')).toBeVisible()
    // Ein Zeichen allein löst keine Suche aus und lässt keinen Ladekreis stehen.
    await suche.fill('Z')
    await expect(page.getByRole('status', { name: 'Anfragen werden geladen' })).toHaveCount(0)

    await suche.fill('')
    await expect(page.getByText('Vordach Musterstraße')).toBeVisible()
    await expect(page.getByText('Zaun Musterweg')).toBeVisible()
})

test('Anfragen: Link auf eine Anfrage außerhalb der Liste lädt sie einzeln, eine fehlende meldet sich', async ({ page }) => {
    await richteAppEin(page)
    await page.goto('anfragen?id=77')
    await expect(page.getByRole('heading', { level: 1, name: 'Geländer Kalenderlink' })).toBeVisible()

    await page.goto('anfragen?id=88')
    await expect(page.getByText('Anfrage nicht gefunden oder keine Verbindung. Bitte später erneut öffnen.')).toBeVisible()
    await expect(page.getByText('Vordach Musterstraße')).toBeVisible()
})
