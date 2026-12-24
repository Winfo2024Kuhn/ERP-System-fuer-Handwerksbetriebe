import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { firmaThema, stubbeFirma } from './hilfen/firma';

// Seite „Firma“: Wechseln, während noch gespeichert wird. Der Wechsel wartet sichtbar auf die Antwort.

/** Ändert die IBAN und speichert; der Server antwortet erst auf `antworte()`. */
async function speichereLangsam(page: Page, oeffne = () => page.goto('/firma?reiter=firma&unterreiter=bank') as Promise<unknown>) {
    const server = await stubbeFirma(page);
    let antworte = () => {};
    const frei = new Promise<void>(resolve => { antworte = resolve; });
    await page.route('**/api/firma', async route => {
        if (route.request().method() === 'PUT') await frei;
        await route.fallback();
    });
    await oeffne();
    await page.getByRole('textbox', { name: 'IBAN' }).fill('DE00 1111 1111 1111 1111 11');
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByRole('textbox', { name: 'IBAN' })).toBeDisabled();
    return { server, antworte };
}

const hinweis = (page: Page) => page.getByRole('status').filter({ hasText: 'Wird noch gespeichert. Danach geht es weiter.' });

test('Firma: Themenwechsel wartet sichtbar auf das Speichern, „Hier bleiben“ bricht nur den Wechsel ab', async ({ page }, info) => {
    const { server, antworte } = await speichereLangsam(page);
    await firmaThema(page, /^Kontakt/).click();
    await expect(hinweis(page)).toBeVisible();

    // Weder über der Speichern-Leiste noch selbst verdeckt.
    const rahmen = hinweis(page).locator('..');
    const kasten = (await rahmen.boundingBox())!;
    const speichern = page.getByRole('button', { name: 'Speichern', exact: true });
    const leiste = (await page.locator('div.sticky').filter({ has: speichern }).boundingBox())!;
    const ueberlappt = kasten.x < leiste.x + leiste.width && leiste.x < kasten.x + kasten.width
        && kasten.y < leiste.y + leiste.height && leiste.y < kasten.y + kasten.height;
    expect(ueberlappt, 'Hinweis überdeckt die Speichern-Leiste').toBe(false);
    const oben = await rahmen.evaluate(el => {
        const { left, top, width, height } = el.getBoundingClientRect();
        return [[4, 4], [width - 4, 4], [4, height - 4], [width - 4, height - 4], [width / 2, height / 2]]
            .every(([x, y]) => el.contains(document.elementFromPoint(left + x, top + y)));
    });
    expect(oben, 'Hinweis ist verdeckt').toBe(true);
    await designPruefung(page, info, 'firma-warten');

    await page.getByRole('button', { name: 'Hier bleiben' }).click();
    await expect(hinweis(page)).toHaveCount(0);
    await expect(page.getByText('Wird gespeichert …')).toBeVisible();

    await firmaThema(page, /^Kontakt/).click();
    await expect(hinweis(page)).toBeVisible();
    antworte();
    await expect(page.getByRole('textbox', { name: 'Telefon' })).toBeVisible();
    await expect(page.getByRole('dialog')).toHaveCount(0);
    await expect(hinweis(page)).toHaveCount(0);
    expect(server.gespeichert).toHaveLength(1);
});

test('Firma: Thema und danach Zurück während des Speicherns führen genau einmal zurück', async ({ page }) => {
    // Über das Menü statt neu geladen: Nur dann läuft „Zurück“ über den Router.
    const { antworte } = await speichereLangsam(page, async () => {
        await page.goto('/einstellungen');
        await page.getByRole('link', { name: 'Firma', exact: true }).click();
        await firmaThema(page, /^Bankverbindung/).click();
    });
    await firmaThema(page, /^Kontakt/).click();
    await page.goBack();
    await expect(page).toHaveURL(/\/firma\?reiter=firma&unterreiter=bank$/);
    antworte();
    await expect(page).toHaveURL(/\/einstellungen/);
});
