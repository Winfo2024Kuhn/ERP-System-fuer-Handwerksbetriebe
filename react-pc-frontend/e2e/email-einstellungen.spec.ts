import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';
import { json, stubbeEmailCenter } from './hilfen/postfaecher';

/**
 * E-Mail-Einstellungen als eigene Seite (Kommunikation › E-Mail). Was in den Reitern
 * passiert, prüfen `email-signaturen.spec.ts` und `abwesenheit.spec.ts`.
 * Backend gestubbt, nur Dummy-Daten (DSGVO).
 */
test('E-Mail-Einstellungen über die Menüleiste öffnen, der Reiter steht in der Adresse', async ({ page }, info) => {
    await stubbeEmailCenter(page);
    await page.route('**/api/email/signatures/meine', (route) => json(route, { message: 'Für dich gibt es kein Benutzerprofil.' }, 404));
    await page.route('**/api/email/abwesenheit/**', (route) => json(route, { message: 'Abwesenheit konnte nicht geladen werden.' }, 500));
    await page.goto('/emails/inbox');

    // Im E-Mail-Center gibt es keinen Einstellungen-Knopf mehr.
    const ordner = page.getByRole('navigation', { name: 'E-Mail-Ordner' });
    await expect(ordner.getByRole('button', { name: 'Posteingang' })).toBeVisible();
    await expect(ordner.getByRole('button', { name: 'Einstellungen', exact: true })).toHaveCount(0);

    await page.getByRole('link', { name: /E-Mail-Einstellungen/ }).click();
    await expect(page).toHaveURL(/\/email-einstellungen$/);
    await expect(inhalt(page).getByRole('heading', { level: 1, name: 'E-Mail-Einstellungen' })).toBeVisible();
    await designPruefung(page, info, 'email-einstellungen-seite');

    await inhalt(page).getByRole('tab', { name: 'Abwesenheit' }).click();
    await expect(page).toHaveURL(/\?reiter=abwesenheit$/);
    await expect(inhalt(page).getByRole('button', { name: 'Erneut versuchen' })).toBeVisible();
    await page.reload();
    await expect(inhalt(page).getByRole('tab', { name: 'Abwesenheit' })).toHaveAttribute('aria-selected', 'true');
});
