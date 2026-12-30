import { expect, test } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { stubbeEinstellungen } from './hilfen/einstellungen';

/** Einstellungen → Zeiterfassung → Wareneingang: umschalten und speichern. Nur Dummy-Daten. */
test('Einstellung: Admin schaltet die erweiterte Wareneingangskontrolle ein', async ({ page }, info) => {
    const stub = await stubbeEinstellungen(page);
    await page.goto('/einstellungen#zeiterfassung/wareneingang');
    const eintrag = page.getByRole('navigation', { name: 'Themen der Zeiterfassung' }).getByRole('link', { name: /Wareneingang/ });
    await expect(eintrag).toContainText('nur Lieferschein scannen');
    await expect(page.getByRole('radio', { name: /Nur Lieferschein scannen/ })).toBeChecked();
    const speichern = page.getByRole('button', { name: 'Speichern', exact: true });
    await designPruefung(page, info, 'einstellungen-wareneingang', { primaerAktion: speichern });

    await page.getByRole('button', { name: 'Mehr zu: Wareneingang' }).click();
    await expect(page.getByRole('dialog', { name: 'Wareneingang' })).toContainText('Schaltest du zurück, bleiben frühere Kontrollen erhalten.');
    await designPruefung(page, info, 'einstellungen-wareneingang-info');
    await page.keyboard.press('Escape');

    await page.getByRole('radio', { name: /Erweiterte Wareneingangskontrolle/ }).check();
    await speichern.click();
    await expect(page.getByText('Einstellung für den Wareneingang gespeichert.')).toBeVisible();
    await expect(eintrag).toContainText('erweiterte Kontrolle');
    expect(stub.geschrieben).toEqual([{ pfad: '/api/einstellungen/wareneingang', body: { erweitert: true } }]);
});
