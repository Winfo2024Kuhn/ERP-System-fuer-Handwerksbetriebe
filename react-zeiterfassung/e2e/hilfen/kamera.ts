import { expect, type Page } from '@playwright/test'

/** Startparameter für Chromium: Testbild statt echter Kamera, Freigabe ohne Nachfrage. */
export const TESTKAMERA = ['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream']

/**
 * Blatt-Erkennung nicht laden: Ob die KI im Chromium-Testbild ein Blatt „sieht“, ist Zufall.
 * Der Scanner fällt dann auf den Auslöser von Hand zurück.
 */
export async function ohneBlattErkennung(page: Page): Promise<void> {
    await page.route(/\/(\.vite\/deps\/scanic\.js|node_modules\/scanic\/|assets\/scanic[-.][^/]*\.js)/, route => route.abort())
}

/** Auslöser von Hand → Zuschneiden → Übernehmen; wartet, bis die Seite links unten angekommen ist. */
export async function seiteVonHandScannen(page: Page, anzahlDanach: number): Promise<void> {
    await expect.poll(() => page.locator('video').evaluate(v => (v as HTMLVideoElement).readyState)).toBeGreaterThanOrEqual(2)
    await page.getByRole('button', { name: 'Foto von Hand aufnehmen' }).tap()
    await expect(page.getByText('Ecken an die Blattkanten ziehen')).toBeVisible()
    await page.getByRole('button', { name: 'Übernehmen' }).tap()
    const name = `Seiten ansehen und bearbeiten (${anzahlDanach} ${anzahlDanach === 1 ? 'Seite' : 'Seiten'})`
    await expect(page.getByRole('button', { name }).locator('img')).toHaveAttribute('src', /^blob:/)
    await expect(page.getByRole('button', { name: `Speichern (${anzahlDanach})` })).toBeEnabled()
}
