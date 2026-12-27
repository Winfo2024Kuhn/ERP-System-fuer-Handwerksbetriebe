import type { Page } from '@playwright/test'
import { test, expect } from './hilfen/test'
import { designPruefung } from './hilfen/design'

/**
 * Startseite: Der Verbindungsstand in der Kopfzeile wechselt von selbst, auch
 * mitten in einem Tipp. Glocke, Zahnrad und Kacheln dürfen dabei weder Platz noch
 * Größe ändern, sonst trifft der Tipp eine leere Fläche und verpufft.
 *
 * DSGVO: nur Dummy-Daten (Max Mustermann). Ohne Backend, alles gestubbt.
 */

const DONNERSTAG = new Date('2026-12-24T09:00:00')

async function vorbereiten(page: Page, vorname: string) {
    // Hält den ersten Abgleich an, bis der Test ihn freigibt. Angehalten wird die
    // Anmeldeprüfung davor: Sie hat kein Zeitlimit. Die Listen danach (Projekte …)
    // bricht die App nach 3 s ab, dann stünde mitten in der Messung schon „Online“ da.
    let freigeben = () => {}
    const sperre = new Promise<void>(r => { freigeben = r })
    let serverErreichbar = true

    await page.clock.setFixedTime(DONNERSTAG)
    await page.addInitScript(name => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: `${name} Mustermann`, vorname: name, nachname: 'Mustermann' }))
    }, vorname)
    await page.route('**/api/**', async route => {
        const pfad = new URL(route.request().url()).pathname
        // Mit dieser HEAD-Anfrage prüft die App vor jedem Abgleich, ob der Server da ist.
        if (route.request().method() === 'HEAD') return route.fulfill({ status: serverErreichbar ? 200 : 503 })
        if (pfad.endsWith('/mein/profil')) {
            await sperre
            return route.fulfill({ json: { id: 1, aktiv: true, vorname, nachname: 'Mustermann' } })
        }
        if (pfad.includes('buchungszeitfenster')) return route.fulfill({ json: { fuehrtZeitkonto: true, eingerichtet: true, hinweis: null } })
        if (pfad.includes('/mein/aktiv')) return route.fulfill({ json: { aktiv: false } })
        if (pfad.includes('/mein/urlaubsverfall')) return route.fulfill({ json: {} })
        return route.fulfill({ json: [] })
    })
    return {
        freigeben: () => freigeben(),
        serverAusfall: () => { serverErreichbar = false },
    }
}

const verbindungsstand = (page: Page, zustand: string) => page.locator('header').getByText(zustand, { exact: true })

const rahmen = async (page: Page, zustand: string) => ({
    glocke: await page.getByRole('button', { name: /^Nachrichten/ }).boundingBox(),
    zahnrad: await page.getByRole('button', { name: 'Einstellungen' }).boundingBox(),
    // Die Pille um den Text: gleich breit in jedem Zustand, auch beim längsten Wort.
    verbindung: await verbindungsstand(page, zustand).locator('..').boundingBox(),
    kachel: await page.getByRole('button', { name: /Zeit erfassen/ }).boundingBox(),
})

for (const breite of [320, 375, 430]) {
    for (const vorname of ['Max', 'Maximilian-Alexander']) {
        test(`Kopfzeile steht still, egal wie die Verbindung wechselt (${breite} px, ${vorname})`, async ({ page, context }, testInfo) => {
            await page.setViewportSize({ width: breite, height: 740 })
            const abgleich = await vorbereiten(page, vorname)
            const kopf = page.locator('header')
            const pruefe = async (zustand: string) => {
                await expect(verbindungsstand(page, zustand)).toBeVisible()
                await designPruefung(page, testInfo, `kopfzeile-${breite}-${vorname}-${zustand.replace(/\W/g, '')}`, {
                    primaerAktion: page.getByRole('button', { name: /^Nachrichten/ }),
                })
                const gemessen = await rahmen(page, zustand)
                // Gilt der Zustand noch? Sonst wäre womöglich schon der nächste gemessen.
                expect(await verbindungsstand(page, zustand).isVisible(), `„${zustand}“ steht nach dem Messen nicht mehr da`).toBe(true)
                return gemessen
            }
            await page.goto('')
            await expect(kopf.getByText('Donnerstag, 24.12.2026')).toBeVisible()

            const gemessen: Record<string, Awaited<ReturnType<typeof rahmen>>> = {}
            gemessen.abgleich = await pruefe('Abgleich…')
            abgleich.freigeben()
            gemessen.online = await pruefe('Online')

            // Antippen gleicht noch einmal ab, diesmal mit Fehler.
            abgleich.serverAusfall()
            const online = kopf.getByRole('button', { name: 'Online' })
            expect((await online.boundingBox())!.height).toBeGreaterThanOrEqual(44)
            await online.tap()
            gemessen.fehler = await pruefe('Sync-Fehler')

            await context.setOffline(true)
            gemessen.offline = await pruefe('Offline')

            const { abgleich: soll, ...andere } = gemessen
            for (const [zustand, ist] of Object.entries(andere)) expect.soft(ist, `verschoben bei „${zustand}“`).toEqual(soll)
            for (const knopf of [soll.glocke!, soll.zahnrad!]) {
                expect(knopf.width).toBeGreaterThanOrEqual(44)
                expect(knopf.height).toBeGreaterThanOrEqual(44)
            }
        })
    }
}
