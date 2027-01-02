import { test, expect } from './hilfen/test';
import { OHNE_EMAILS, stubbeBenachrichtigungen } from './hilfen/benachrichtigungen';
import { designPruefung } from './hilfen/design';

/** Fenster der Glocke: zeigt das Wichtigste, ohne die Seite zu verlassen. */

test('zeigt Aufgaben und Neuigkeiten, ein Klick führt direkt zur Aufgabe', async ({ page }, info) => {
    const stub = await stubbeBenachrichtigungen(page, { nichtMitgeschickt: { EMAILS: 9 } });
    await page.goto('/projekte');

    const glocke = page.getByRole('button', { name: /^Benachrichtigungen/ });
    await expect(glocke).toHaveAccessibleName('Benachrichtigungen: 6 zu tun, 15 Neuigkeiten');
    await expect(glocke).toHaveText('6');
    await glocke.click();
    const fenster = page.getByRole('dialog', { name: 'Benachrichtigungen' });
    await expect(fenster).toBeInViewport({ ratio: 1 });
    await expect(page).toHaveURL(/\/projekte/);
    await expect(fenster.getByRole('link', { name: '12 ungelesene E-Mails' })).toBeVisible();
    // Liegt wirklich obenauf: An jeder Ecke trifft ein Klick das Fenster.
    expect(await fenster.evaluate(el => {
        const r = el.getBoundingClientRect();
        return [[r.left + 12, r.top + 12], [r.right - 12, r.top + 12], [r.left + 12, r.bottom - 12], [r.right - 12, r.bottom - 12]]
            .every(([x, y]) => el.contains(document.elementFromPoint(x, y)));
    })).toBe(true);
    await designPruefung(page, info, 'glocke-fenster', { primaerAktion: fenster.getByRole('link', { name: 'Alle anzeigen' }) });

    await fenster.getByRole('link', { name: /RE-2026-014/ }).click();
    await expect(page).toHaveURL(/\/offeneposten/);
    await expect(fenster).toHaveCount(0);
    expect(stub.geschrieben).toEqual([]);
});

test('Tastatur: öffnen, durchtabben, mit Escape zurück zur Glocke', async ({ page }) => {
    await stubbeBenachrichtigungen(page);
    await page.goto('/projekte');

    const glocke = page.getByRole('button', { name: /^Benachrichtigungen/ });
    await expect(glocke).toHaveText('6');
    await glocke.press('Enter');
    const fenster = page.getByRole('dialog', { name: 'Benachrichtigungen' });
    await expect(fenster).toBeFocused();
    await page.keyboard.press('Tab');
    await expect(fenster.getByRole('link', { name: /RE-2026-014/ })).toBeFocused();
    await page.keyboard.press('Escape');
    await expect(fenster).toHaveCount(0);
    await expect(glocke).toBeFocused();

    await glocke.click();
    await fenster.getByRole('link', { name: 'Alle anzeigen' }).focus();
    await page.keyboard.press('Tab');
    await expect(fenster).toHaveCount(0);
});

test('nur Neuigkeiten: Punkt statt Zahl; nichts offen: „Alles erledigt.“', async ({ page }, info) => {
    const stub = await stubbeBenachrichtigungen(page, { meldungen: OHNE_EMAILS });
    await page.goto('/projekte');
    const glocke = page.getByRole('button', { name: /^Benachrichtigungen/ });
    await expect(glocke).toHaveAccessibleName('Benachrichtigungen: 0 zu tun, 3 Neuigkeiten');
    await expect(glocke).toHaveText('');
    await expect(page.getByTestId('glocke-punkt')).toBeVisible();
    await glocke.click();
    const fenster = page.getByRole('dialog', { name: 'Benachrichtigungen' });
    await expect(fenster.getByText('Nichts zu tun.')).toBeVisible();
    await designPruefung(page, info, 'glocke-nur-neuigkeiten');

    await fenster.getByRole('link', { name: 'Alle anzeigen' }).click();
    await page.getByRole('button', { name: 'Alle als gelesen markieren' }).click();
    await expect.poll(() => stub.geschrieben.length).toBe(1);
    await expect(page.getByTestId('glocke-punkt')).toHaveCount(0);
    await glocke.click();
    await expect(fenster.getByText('Alles erledigt.')).toBeVisible();
    await designPruefung(page, info, 'glocke-leer');
});
