import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { stubbeLeistungenApi } from './hilfen/leistungen';

/**
 * Seite „Leistungen & Kategorien“: Die Einheit einer Leistung ist freier Text
 * mit Vorschlägen (m, Std, km, psch …). /api gestubbt über e2e/hilfen/leistungen.ts,
 * nur Dummy-Daten.
 */

test('Einheit einer Leistung: Vorschlag per Tastatur, eigene Einheit, Pflichtfeld und Info', async ({ page }, testInfo) => {
    const stand = await stubbeLeistungenApi(page);
    await page.goto('/leistungen?ordner=2');

    const liste = page.getByRole('list', { name: 'Leistungen' });
    await liste.getByRole('button', { name: /^Glasbrüstung/ }).click();
    const formular = page.getByRole('region', { name: 'Leistung bearbeiten' });
    const einheit = formular.getByRole('combobox', { name: /^Einheit/ });
    await expect(einheit).toHaveValue('m');

    // Info neben der Beschriftung
    await formular.getByRole('button', { name: 'Mehr zu: Einheit der Leistung' }).click();
    await expect(page.getByText('Eigene Einheiten wie „Sack“ sind erlaubt.', { exact: false })).toBeVisible();
    await designPruefung(page, testInfo, 'leistung-einheit-info');
    await page.keyboard.press('Escape');

    // Vorschläge: Klick zeigt alle, Tippen filtert, Pfeil + Enter übernimmt
    await einheit.click();
    const vorschlaege = page.getByRole('listbox', { name: 'Vorschläge für die Einheit' });
    await expect(vorschlaege.getByRole('option')).toHaveCount(13);
    await expect(vorschlaege.getByRole('option', { name: 'm – Laufende Meter' })).toHaveAttribute('aria-selected', 'true');
    await designPruefung(page, testInfo, 'leistung-einheit-vorschlaege', {
        primaerAktion: formular.getByRole('button', { name: 'Speichern' }),
    });
    await einheit.fill('kilo');
    await expect(vorschlaege.getByRole('option')).toHaveText(['kg – Kilogramm', 'km – Kilometer']);
    await einheit.press('ArrowDown');
    await einheit.press('ArrowDown');
    await einheit.press('Enter');
    await expect(einheit).toHaveValue('km');
    await expect(vorschlaege).toBeHidden();

    await formular.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Leistung gespeichert.')).toBeVisible();
    expect(stand.mitschrift.leistungGeaendert.at(-1)).toMatchObject({ name: 'Glasbrüstung', unit: 'km' });
    await expect(liste.getByRole('button', { name: /^Glasbrüstung 420,00 € \/ km/ })).toBeVisible();

    // Leer geht nicht: Hinweis am Feld, nichts wird gesendet
    const vorherGesendet = stand.mitschrift.leistungGeaendert.length;
    await einheit.fill('');
    await formular.getByRole('button', { name: 'Speichern' }).click();
    await expect(formular.getByText('Bitte geben Sie eine Einheit an, z. B. m, Std oder km.').first()).toBeVisible();
    await expect(einheit).toHaveAttribute('aria-invalid', 'true');
    expect(stand.mitschrift.leistungGeaendert).toHaveLength(vorherGesendet);
    await designPruefung(page, testInfo, 'leistung-einheit-pflicht', {
        primaerAktion: formular.getByRole('button', { name: 'Speichern' }),
    });

    // Eigene Einheit, die in keiner Liste steht; mehr als 20 Zeichen lassen sich nicht eintippen
    await einheit.fill('Sack');
    await expect(vorschlaege).toBeHidden();
    await formular.getByRole('button', { name: 'Speichern' }).click();
    await expect(liste.getByRole('button', { name: /^Glasbrüstung 420,00 € \/ Sack/ })).toBeVisible();
    expect(stand.mitschrift.leistungGeaendert.at(-1)).toMatchObject({ unit: 'Sack' });
    await einheit.fill('');
    await einheit.pressSequentially('x'.repeat(22));
    await expect(einheit).toHaveValue('x'.repeat(20));
});
