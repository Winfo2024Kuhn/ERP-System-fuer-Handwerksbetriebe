import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'
import { ohneBlattErkennung, seiteVonHandScannen, TESTKAMERA } from './hilfen/kamera'

/*
 * „Dokumente scannen“ im Ganzen (#627): Kachel → Kamera → Speichern → Liste, Berichtigen, nicht
 * erlaubte Arten und Scannen ohne Netz. Nur Dummy-Daten (Max Mustermann, Stahlhandel Muster).
 */

test.use({ permissions: ['camera'], launchOptions: { args: TESTKAMERA } })

type Scan = Record<string, unknown> & { id: number; stand: string }

const LIEFERSCHEIN = { typ: 'LIEFERSCHEIN', name: 'Lieferschein' }
const ABGELEHNT = {
    stand: 'NICHT_ERLAUBT', art: 'RECHNUNG', artName: 'Rechnung', nummer: null, datum: null, lieferantId: null, lieferantName: null, gelesenerLieferant: null,
    meldung: 'Das ist eine Rechnung. Rechnungen darfst du nicht scannen. Wende dich an deinen Administrator.',
}
const LIEFERANT_OFFEN = {
    stand: 'LIEFERANT_OFFEN', nummer: 'LS-4712', lieferantId: null, lieferantName: null, gelesenerLieferant: 'Stahlhandel Muster',
    lieferantVorschlaege: [{ id: 3, name: 'Stahlhandel Muster GmbH' }, { id: 4, name: 'Stahlhandel Musterstadt' }],
}

function scan(teil: Partial<Scan>): Scan {
    return {
        id: 1, stand: 'FERTIG', uploadDatum: '2026-12-01T08:00:00', art: 'LIEFERSCHEIN', artName: 'Lieferschein', nummer: 'LS-4711', datum: '2026-11-30',
        lieferantId: 3, lieferantName: 'Stahlhandel Muster', gelesenerLieferant: 'Stahlhandel Muster', lieferantVorschlaege: [], betragBrutto: null,
        aufteilung: 'VOLLSTAENDIG', meldung: null, nachtraeglichErlaubt: false, positionenGelesen: true, aenderbar: true, hatVorschau: true, version: 0, ...teil,
    }
}

/** Nachgestellter Server mit Gedächtnis. `ergebnis` ist, was die KI aus dem nächsten Upload liest. */
async function vorbereiten(page: Page, anfang: { scans?: Scan[]; ergebnis?: Partial<Scan>; arten?: object[] } = {}) {
    const server = {
        scans: anfang.scans ?? [], netz: true, uploads: 0, gelesen: [] as number[], abfragen: 0,
        /** Nach „Verstanden“ nicht mehr in der Liste, einzeln aber weiter abrufbar. */
        gesehen: [] as Scan[],
        aenderungen: [] as unknown[], arten: anfang.arten ?? [LIEFERSCHEIN], darfAufteilen: false,
    }
    await page.addInitScript(() => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann', vorname: 'Max', nachname: 'Mustermann' }))
    })
    await ohneBlattErkennung(page)
    await page.route('**/api/**', route => {
        const anfrage = route.request()
        const url = new URL(anfrage.url())
        const pfad = url.pathname
        const art = anfrage.method()
        if (pfad.includes('/mein/profil')) return route.fulfill({ json: { id: 1, aktiv: true, vorname: 'Max', nachname: 'Mustermann' } })
        if (pfad === '/api/buchhaltung/mobile/belege/6') return route.fulfill({ json: { id: 6, kiAnalyseStatus: 'DONE', belegNummer: 'B-6', positionen: POSITIONEN } })
        if (pfad === '/api/buchhaltung/mobile/belege/6/positionen') {
            server.aenderungen.push(anfrage.postDataJSON())
            server.scans = server.scans.map(s => s.id === 6 ? { ...s, stand: 'FERTIG' } : s)
            return route.fulfill({ json: {} })
        }
        if (!pfad.startsWith('/api/scans')) return route.fulfill({ json: [] })
        if (!server.netz) return route.abort('internetdisconnected')
        if (pfad === '/api/scans/rechte') {
            return route.fulfill({ json: {
                darfScannen: true, arten: server.arten, darfAufteilen: server.darfAufteilen,
                nichtAngenommen: server.scans.filter(s => s.stand === 'NICHT_ERLAUBT').length,
            } })
        }
        if (pfad === '/api/scans' && art === 'POST') {
            server.uploads++
            const neu = scan({ id: 100 + server.uploads, stand: 'WIRD_GELESEN', art: null, artName: null, nummer: null, datum: null, lieferantId: null, lieferantName: null, gelesenerLieferant: null, hatVorschau: false })
            server.scans.unshift(neu)
            return route.fulfill({ json: neu })
        }
        if (pfad === '/api/scans') {
            server.abfragen++
            const antwort = structuredClone(server.scans)
            return route.fulfill({ json: { eintraege: antwort, hatMehr: false } })
        }
        const [, id, was] = /^\/api\/scans\/(\d+)(?:\/(\w+))?$/.exec(pfad)!
        const gemeint = [...server.scans, ...server.gesehen].find(s => s.id === Number(id))
        if (!gemeint) return route.fulfill({ status: 404, json: { message: 'Diesen Scan gibt es nicht mehr.' } })
        if (was === 'vorschau') return route.fulfill({ contentType: 'image/svg+xml', body: PAPIER })
        if (was === 'gesehen') {
            server.gelesen.push(gemeint.id)
            server.gesehen.push(gemeint)
            server.scans = server.scans.filter(s => s !== gemeint)
            return route.fulfill({ status: 204 })
        }
        if (art === 'GET') {
            server.abfragen++
            // Beim nächsten Abruf ist die KI fertig.
            if (gemeint.stand === 'WIRD_GELESEN') server.scans = server.scans.map(s => s === gemeint ? scan({ ...anfang.ergebnis, id: s.id }) : s)
        }
        if (art === 'PUT') {
            const neu = anfrage.postDataJSON() as { art: string; lieferantId: number | null }
            server.aenderungen.push(neu)
            Object.assign(gemeint, scan({ ...gemeint, ...neu, artName: 'Lieferschein', meldung: null, stand: 'FERTIG', lieferantId: 3, lieferantName: 'Stahlhandel Muster GmbH' }))
        }
        return route.fulfill({ json: gemeint })
    })
    return server
}

const POSITIONEN = [
    { id: 61, beschreibung: 'Schlüsselschrauben M10 verzinkt', menge: 2, einheit: 'Pack', einzelpreis: 11.9, betragNetto: null, betragBrutto: 23.8, mwstSatz: 19, istFuerFirma: false },
    { id: 62, beschreibung: 'Schokolade', menge: 1, einheit: 'Stück', einzelpreis: 2.14, betragNetto: null, betragBrutto: 2.14, mwstSatz: 7, istFuerFirma: false },
]
const KASSENBON = { id: 6, stand: 'POSITIONEN_OFFEN', art: 'BELEG', artName: 'Kassenbon oder Beleg', nummer: null, lieferantId: null, lieferantName: null, betragBrutto: 1234.5, aufteilung: 'TEILWEISE' }

/** Sieht im Bild wie ein Lieferschein aus und enthält nur Musterdaten. */
const PAPIER = `<svg xmlns="http://www.w3.org/2000/svg" width="840" height="1188"><rect width="840" height="1188" fill="#fff"/>
<g font-family="sans-serif" fill="#334155"><text x="70" y="120" font-size="38" font-weight="700">Stahlhandel Muster</text><text x="70" y="250" font-size="30">Lieferschein LS-4711</text></g>
<g fill="#cbd5e1">${Array.from({ length: 9 }, (_, i) => `<rect x="70" y="${340 + i * 60}" width="${i % 3 === 0 ? 700 : 560}" height="16"/>`).join('')}</g></svg>`

async function scanneEineSeite(page: Page) {
    await seiteVonHandScannen(page, 1)
    await page.getByRole('button', { name: 'Speichern (1)' }).tap()
    await expect(page.getByRole('dialog', { name: 'Dokument scannen' })).toBeHidden()
}

/** Startseite → Kamera → Speichern → sofort weiter, ohne Rückfrage. */
async function scanneUndGeheZuProjekten(page: Page) {
    await page.goto('')
    await page.getByRole('button', { name: /Dokumente scannen/ }).tap()
    await scanneEineSeite(page)
    await expect(page.getByText('Du kannst weiterarbeiten. Wir sagen dir Bescheid, wenn der Scan gelesen ist.')).toBeVisible()
    await page.getByRole('button', { name: 'Zurück' }).tap()
    await page.getByRole('button', { name: 'Projekte' }).tap()
    await expect(page.getByRole('heading', { name: 'Projekte' })).toBeVisible()
}

test('Von der Startseite direkt in die Kamera, der Lieferschein wird von selbst fertig', async ({ page }, info) => {
    const server = await vorbereiten(page)
    await page.goto('')
    const kachel = page.getByRole('button', { name: /Dokumente scannen/ })
    await expect(kachel).toContainText('Lieferscheine')
    await kachel.tap()
    await expect(page.getByRole('dialog', { name: 'Dokument scannen' })).toBeVisible()
    await scanneEineSeite(page)

    await expect(page.getByText('Du darfst scannen: Lieferscheine')).toBeVisible()
    await expect(page.getByText('Gespeichert, wird gelesen …')).toBeVisible()
    await expect(page.getByRole('button', { name: /Lieferschein LS-4711.*Liegt beim Lieferanten/ })).toBeVisible({ timeout: 15_000 })
    await designPruefung(page, info, 'scannen-liste-fertig', { primaerAktion: page.getByRole('button', { name: 'Scannen', exact: true }) })

    // Ist alles gelesen, fragt die Seite nicht weiter nach.
    const danach = server.abfragen
    await page.waitForTimeout(6000)
    expect(server.abfragen).toBe(danach)

    // „Zurück“ führt zur Startseite, nicht noch einmal in die Kamera.
    await page.getByRole('button', { name: 'Zurück' }).tap()
    await expect(kachel).toBeVisible()
})

test('„Zurück“ am Handy schließt die Kamera und landet in der Liste', async ({ page }) => {
    await vorbereiten(page)
    await page.goto('')
    await page.getByRole('button', { name: /Dokumente scannen/ }).tap()
    const kamera = page.getByRole('dialog', { name: 'Dokument scannen' })
    await seiteVonHandScannen(page, 1)
    // Mit aufgenommener Seite wird erst nachgefragt.
    await page.goBack()
    await page.getByRole('button', { name: 'Weiter scannen' }).tap()
    await expect(kamera).toBeVisible()
    await page.goBack()
    await page.getByRole('button', { name: 'Verwerfen' }).tap()
    await expect(kamera).toBeHidden()
    await expect(page.getByText('Du hast noch nichts gescannt')).toBeVisible()
    await page.goBack()
    await expect(page.getByRole('button', { name: /Dokumente scannen/ })).toBeVisible()
})

test('Lieferant offen: Vorschlag antippen und speichern', async ({ page }, info) => {
    const server = await vorbereiten(page, { scans: [scan({ id: 7, ...LIEFERANT_OFFEN })] })
    await page.goto('dokumente-scannen')
    await page.getByRole('button', { name: /LS-4712.*Lieferant auswählen/ }).tap()
    const detail = page.getByRole('dialog', { name: 'Lieferschein LS-4712' })
    await expect(detail.getByText('Gelesen: „Stahlhandel Muster“')).toBeVisible()
    await expect(detail.getByRole('img', { name: 'Erste Seite des Scans' })).toBeVisible()
    await expect(detail.getByRole('button', { name: 'Speichern' })).toBeDisabled()
    await detail.getByText('Stahlhandel Muster GmbH').tap()
    const speichern = detail.getByRole('button', { name: 'Speichern' })
    await designPruefung(page, info, 'scannen-berichtigen', { primaerAktion: speichern })
    await speichern.tap()
    await expect(detail).toBeHidden()
    expect(server.aenderungen).toEqual([{ art: 'LIEFERSCHEIN', lieferantId: 3, aufteilung: 'VOLLSTAENDIG', version: 0 }])
    await expect(page.getByRole('button', { name: /LS-4712.*Liegt beim Lieferanten/ })).toBeVisible()
})

test('Rechnung nicht erlaubt: Meldung kommt von selbst, „Verstanden“ räumt auf', async ({ page }, info) => {
    const server = await vorbereiten(page, { ergebnis: ABGELEHNT })
    await page.goto('dokumente-scannen')
    await page.getByRole('button', { name: 'Scannen', exact: true }).tap()
    await scanneEineSeite(page)
    const meldung = page.getByRole('dialog', { name: 'Nicht angenommen' })
    await expect(meldung.getByText(/Rechnungen darfst du nicht scannen/)).toBeVisible({ timeout: 15_000 })
    const verstanden = meldung.getByRole('button', { name: 'Verstanden' })
    await designPruefung(page, info, 'scannen-nicht-erlaubt', { primaerAktion: verstanden })
    await verstanden.tap()
    await expect(page.getByText('Du hast noch nichts gescannt')).toBeVisible()
    expect(server.gelesen).toEqual([101])
})

test('Falsch erkannt: ein Tipp nimmt den Lieferschein doch an', async ({ page }) => {
    const server = await vorbereiten(page, { scans: [scan({ id: 9, ...ABGELEHNT })] })
    await page.goto('')
    // Die App war zu: Hinweis auf der Startseite, rote Karte in der Liste, nichts springt auf.
    await page.getByRole('button', { name: '1 Scan nicht angenommen' }).tap()
    await page.getByRole('button', { name: /Rechnung.*Nicht angenommen/ }).tap()
    await page.getByRole('button', { name: 'Falsch erkannt? Das ist ein Lieferschein' }).tap()
    await expect(page.getByRole('dialog', { name: 'Nicht angenommen' })).toBeHidden()
    await expect(page.getByText('Liegt beim Lieferanten')).toBeVisible()
    expect(server.aenderungen).toEqual([{ art: 'LIEFERSCHEIN', lieferantId: null, aufteilung: 'VOLLSTAENDIG', version: 0 }])
})

test('Ohne Netz: der Scan übersteht das Schließen der App und geht später hoch', async ({ page }, info) => {
    const server = await vorbereiten(page)
    await page.goto('dokumente-scannen')
    await expect(page.getByText('Du hast noch nichts gescannt')).toBeVisible()
    server.netz = false
    await page.getByRole('button', { name: 'Scannen', exact: true }).tap()
    await scanneEineSeite(page)
    const wartet = page.getByText('Auf dem Handy gespeichert. Wird hochgeladen, sobald du Netz hast.')
    await expect(wartet).toBeVisible()

    await page.reload()
    await expect(wartet).toBeVisible()
    // Nach dem Neuladen springt die Kamera nicht von selbst auf.
    await expect(page.getByRole('dialog', { name: 'Dokument scannen' })).toBeHidden()
    await designPruefung(page, info, 'scannen-ohne-netz')
    expect(server.uploads).toBe(0)

    server.netz = true
    await page.evaluate(() => window.dispatchEvent(new Event('online')))
    await expect(page.getByRole('button', { name: /LS-4711/ })).toBeVisible({ timeout: 15_000 })
    await expect(wartet).toBeHidden()
    expect(server.uploads).toBe(1)
})

test('„Nur Teile“: Positionen anhaken und speichern', async ({ page }, info) => {
    const server = await vorbereiten(page, { scans: [scan(KASSENBON)], arten: [LIEFERSCHEIN, { typ: 'BELEG', name: 'Kassenbon oder Beleg' }] })
    server.darfAufteilen = true
    await page.goto('dokumente-scannen')
    await page.getByRole('button', { name: /Kassenbon oder Beleg.*Positionen auswählen/ }).tap()
    await page.getByRole('dialog').getByRole('button', { name: 'Positionen auswählen' }).tap()
    await page.getByRole('checkbox', { name: /Schlüsselschrauben/ }).check()
    await expect(page.getByText('1 von 2 ausgewählt')).toBeVisible()
    const speichern = page.getByRole('button', { name: 'Speichern' })
    await designPruefung(page, info, 'scannen-positionen', { primaerAktion: speichern })
    await speichern.tap()
    await expect(page.getByText('Auswahl gespeichert.')).toBeVisible()
    expect(server.aenderungen).toEqual([{ firmaPositionIds: [61] }])
    await expect(page.getByRole('dialog', { name: 'Kassenbon oder Beleg' }).getByText('Fertig, liegt im Büro')).toBeVisible()
})

for (const breite of [320, 375]) {
    test(`Weiterarbeiten: der Hinweis kommt bei ${breite} px auf einer anderen Seite und „Ansehen“ öffnet den Scan`, async ({ page }, info) => {
        await page.setViewportSize({ width: breite, height: breite === 320 ? 568 : 800 })
        await vorbereiten(page, { ergebnis: LIEFERANT_OFFEN })
        await scanneUndGeheZuProjekten(page)
        const hinweis = page.getByRole('alert')
        await expect(hinweis).toContainText('Lieferschein LS-4712: Lieferant auswählen', { timeout: 15_000 })
        await designPruefung(page, info, `scannen-${breite}-hinweis`)
        await hinweis.getByRole('button', { name: 'Ansehen' }).tap()
        const detail = page.getByRole('dialog', { name: 'Lieferschein LS-4712' })
        await expect(detail.getByText('Gelesen: „Stahlhandel Muster“')).toBeVisible()
        await expect(hinweis).toBeHidden()
        // Zurück: erst in die Liste, dann wieder zu den Projekten.
        await page.goBack()
        await expect(detail).toBeHidden()
        await page.goBack()
        await expect(page.getByRole('heading', { name: 'Projekte' })).toBeVisible()
    })

    test(`Nicht angenommen: bei ${breite} px nur ein Hinweis, der Dialog erst nach „Ansehen“`, async ({ page }, info) => {
        await page.setViewportSize({ width: breite, height: breite === 320 ? 568 : 800 })
        await vorbereiten(page, { ergebnis: ABGELEHNT })
        await scanneUndGeheZuProjekten(page)
        const hinweis = page.getByRole('alert')
        await expect(hinweis).toContainText('Rechnungen darfst du nicht scannen', { timeout: 15_000 })
        await expect(page.getByRole('dialog')).toBeHidden()
        await designPruefung(page, info, `scannen-${breite}-hinweis-abgelehnt`)
        await hinweis.getByRole('button', { name: 'Ansehen' }).tap()
        await page.getByRole('dialog', { name: 'Nicht angenommen' }).getByRole('button', { name: 'Verstanden' }).tap()
        await expect(page.getByText('Du hast noch nichts gescannt')).toBeVisible()
        // Weggetippt bleibt weg, auch wenn der Server den Scan einzeln noch kennt.
        await page.waitForTimeout(1000)
        await expect(page.getByRole('button', { name: /Nicht angenommen/ })).toBeHidden()
        await page.goBack()
        await expect(page.getByRole('heading', { name: 'Projekte' })).toBeVisible()
        await expect(page.getByRole('dialog')).toBeHidden()
    })
}

for (const breite of [320, 375, 430]) {
    test(`Ansichten bei ${breite} px Breite`, async ({ page }, info) => {
        await page.setViewportSize({ width: breite, height: breite === 320 ? 568 : 800 })
        // Werkstatt: darf nur Lieferscheine. Die Rechnung wurde deshalb nicht angenommen.
        const server = await vorbereiten(page, {
            scans: [
                scan({ id: 9, ...ABGELEHNT }), scan({ id: 8, ...LIEFERANT_OFFEN }),
                scan({ id: 7, nummer: 'LS-2026-000123-B', lieferantName: 'Stahl- und Metallgroßhandel Musterstadt GmbH & Co. KG' }),
            ],
        })
        await page.goto('')
        await page.getByRole('button', { name: /Dokumente scannen/ }).scrollIntoViewIfNeeded()
        await designPruefung(page, info, `scannen-${breite}-startseite`)

        await page.goto('dokumente-scannen')
        await expect(page.getByRole('button', { name: /Lieferant auswählen/ })).toBeVisible()
        await expect(page.getByText('Du darfst scannen: Lieferscheine')).toBeVisible()
        await expect(page.locator('main img').first()).toBeVisible()
        await designPruefung(page, info, `scannen-${breite}-liste`, { primaerAktion: page.getByRole('button', { name: 'Scannen', exact: true }) })

        await page.getByRole('button', { name: 'Mehr zu: Dokumente scannen' }).tap()
        await expect(page.getByText('Was bewirkt das?')).toBeVisible()
        await designPruefung(page, info, `scannen-${breite}-info`)
        await page.keyboard.press('Escape')
        await expect(page.getByText('Was bewirkt das?')).toBeHidden()

        await page.getByRole('button', { name: /Nicht angenommen/ }).tap()
        await expect(page.getByRole('button', { name: 'Falsch erkannt? Das ist ein Lieferschein' })).toBeVisible()
        await designPruefung(page, info, `scannen-${breite}-nicht-erlaubt`)
        await page.keyboard.press('Escape')
        await expect(page.getByRole('dialog')).toBeHidden()

        await page.getByRole('button', { name: /Lieferant auswählen/ }).tap()
        await expect(page.getByRole('img', { name: 'Erste Seite des Scans' })).toBeVisible()
        await designPruefung(page, info, `scannen-${breite}-berichtigen`, { primaerAktion: page.getByRole('button', { name: 'Speichern' }) })
        await page.getByRole('button', { name: 'Schließen' }).tap()

        // Büro: darf alles, auch Kassenbons aufteilen.
        server.arten = [LIEFERSCHEIN, { typ: 'RECHNUNG', name: 'Rechnung' }, { typ: 'BELEG', name: 'Kassenbon oder Beleg' }]
        server.darfAufteilen = true
        server.scans = [scan(KASSENBON)]
        await page.goto('dokumente-scannen')
        await page.getByRole('button', { name: /Kassenbon oder Beleg/ }).tap()
        await page.getByText('Nur Teile', { exact: true }).scrollIntoViewIfNeeded()
        await designPruefung(page, info, `scannen-${breite}-kassenbon`)
        await page.getByRole('button', { name: 'Schließen' }).tap()

        await page.getByRole('button', { name: 'Scannen', exact: true }).tap()
        await seiteVonHandScannen(page, 1)
        await designPruefung(page, info, `scannen-${breite}-kamera`)
    })
}
