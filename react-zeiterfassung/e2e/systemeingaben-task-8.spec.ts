import { test, expect } from './hilfen/test'

test('Datum im eigenen mobilen Kalender wählen', async ({ page }, info) => {
    const nativeDialogs: string[] = []
    page.on('dialog', async dialog => { nativeDialogs.push(dialog.type()); await dialog.dismiss() })
    await page.addInitScript(() => {
        localStorage.setItem('zeiterfassung_token', 'test-token')
        localStorage.setItem('zeiterfassung_mitarbeiter', JSON.stringify({ id: 1, name: 'Max Mustermann', vorname: 'Max', nachname: 'Mustermann' }))
    })
    await page.route('**/api/**', async route => {
        const path = new URL(route.request().url()).pathname
        const body = path.includes('/mein/profil') ? { id: 1, aktiv: true, vorname: 'Max', nachname: 'Mustermann' }
            : path.includes('buchungszeitfenster') ? { fuehrtZeitkonto: true, eingerichtet: true, hinweis: null }
            : path.endsWith('/resturlaub') ? { verbleibend: 20 } : []
        await route.fulfill({ json: body })
    })
    await page.goto('urlaub')
    const trigger = page.getByRole('button', { name: 'Vom (Erster Tag)' })
    await trigger.click()
    const calendar = page.getByRole('dialog', { name: 'Vom (Erster Tag)' })
    await expect(calendar).toBeVisible()
    await expect(page.locator('input[type=date], input[type=number], select')).toHaveCount(0)
    const bounds = await calendar.boundingBox()
    expect(bounds!.x).toBeGreaterThanOrEqual(0)
    expect(bounds!.x + bounds!.width).toBeLessThanOrEqual(393)
    expect(bounds!.y + bounds!.height).toBeLessThanOrEqual(852)
    await page.screenshot({ path: info.outputPath('task8-kalender-handy.png') })
    const heute = new Date()
    const tag = new Date(heute.getFullYear(), heute.getMonth(), 20).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' })
    await calendar.getByRole('button', { name: tag, exact: true }).tap()
    await expect(trigger).toHaveText(tag)
    await expect(trigger).toBeFocused()
    await trigger.click()
    await page.keyboard.press('Escape')
    await expect(calendar).toBeHidden()
    expect(nativeDialogs).toEqual([])
})
