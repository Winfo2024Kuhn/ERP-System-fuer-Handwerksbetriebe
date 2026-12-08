import type { Page } from '@playwright/test'
import { expect, test } from './hilfen/test'
import { designPruefung } from './hilfen/design'

// Der QR-Code aus dem Büro öffnet `…/zeiterfassung/#token=<Code>`. Der Code reist danach nur im
// Header `X-Auth-Token`, nie in einer Adresse. Erfundener Code, nur Dummy-Daten (DSGVO).
const CODE = '0f8e2c1a-9b7d-4e3f-a6c5-1d2b3c4e5f60'
const PROFIL = '/api/zeiterfassung/mein/profil'

/** Merkt sich alle API-Adressen und die Header der Anmeldeprüfung. */
async function stubbeApi(page: Page, profilStatus = 200) {
    const adressen: string[] = []
    const profilHeader: (string | undefined)[] = []
    await page.route('**/api/**', route => {
        const adresse = route.request().url()
        adressen.push(adresse)
        if (new URL(adresse).pathname === PROFIL) {
            profilHeader.push(route.request().headers()['x-auth-token'])
            return profilStatus === 200
                ? route.fulfill({ json: { id: 7, vorname: 'Max', nachname: 'Mustermann', aktiv: true } })
                : route.fulfill({ status: profilStatus, json: {} })
        }
        return route.fulfill({ json: [] })
    })
    return { adressen, profilHeader }
}

test('meldet sich über den QR-Link an und nimmt den Code sofort aus der Adresse', async ({ page }) => {
    const { adressen, profilHeader } = await stubbeApi(page)

    await page.goto(`./#token=${CODE}`)

    await expect.poll(() => page.evaluate(() => localStorage.getItem('zeiterfassung_token'))).toBe(CODE)
    await expect(page.getByRole('button', { name: 'Online', exact: true })).toBeVisible()
    expect(page.url()).not.toContain(CODE)
    expect(page.url()).not.toContain('token=')
    expect(profilHeader[0]).toBe(CODE)
    expect(adressen.filter(a => a.includes(CODE))).toEqual([])
})

test('liest ausgedruckte QR-Codes mit ?token= weiter', async ({ page }) => {
    const { adressen, profilHeader } = await stubbeApi(page)

    await page.goto(`./?token=${CODE}`)

    await expect.poll(() => page.evaluate(() => localStorage.getItem('zeiterfassung_token'))).toBe(CODE)
    expect(page.url()).not.toContain('token=')
    expect(profilHeader[0]).toBe(CODE)
    expect(adressen.filter(a => a.includes(CODE))).toEqual([])
})

test('ein im Büro ersetzter Code meldet das Handy ab und sagt, was zu tun ist', async ({ page }, testInfo) => {
    await page.addInitScript(code => {
        localStorage.setItem('zeiterfassung_token', code)
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 7, name: 'Max Mustermann' }))
    }, CODE)
    await stubbeApi(page, 401)

    await page.goto('./')

    const hinweis = page.getByRole('status').filter({ hasText: 'Dieses Handy ist abgemeldet.' })
    await expect(hinweis).toContainText('Bitte im Büro einen neuen QR-Code holen und scannen.')
    expect(await page.evaluate(() => localStorage.getItem('zeiterfassung_token'))).toBeNull()
    await designPruefung(page, testInfo, 'handy-abgemeldet', {
        primaerAktion: page.getByRole('button', { name: /Kamera öffnen/ }),
    })
})
