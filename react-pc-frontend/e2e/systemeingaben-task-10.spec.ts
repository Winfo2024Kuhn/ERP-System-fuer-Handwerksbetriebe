import { test, expect } from './hilfen/test';
import { designPruefung, uebergaengeAusklingenLassen } from './hilfen/design';
import { beleg, stubbeKasse } from './hilfen/kasse';

/** Kommawerte, eigene Picker und die Lage der Meldungen auf „Kasse“ und „Belege“. Nur Dummy-Daten. */

test('Beleg prüfen: Kommawerte und eigener Kalender, nie Browser-Felder', async ({ page }, info) => {
    const native: string[] = [];
    page.on('dialog', async (d) => { native.push(d.type()); await d.dismiss(); });
    const s = await stubbeKasse(page, { belege: [beleg({ id: 1, zahlungsart: 'EC-Karte', belegKategorie: 'BANK', betragBrutto: 0, betragNetto: null, platz: 'KASSENBONS', seite: 'BELEGE' })] });
    await page.goto('/belege?belegId=1');
    const dialog = page.getByRole('dialog', { name: 'Belege prüfen' });
    const speichern = dialog.getByRole('button', { name: 'Speichern', exact: true });
    const betrag = dialog.getByRole('textbox', { name: 'Betrag', exact: true });
    if (!await betrag.isVisible()) await dialog.getByRole('button', { name: 'Angaben bearbeiten' }).click();
    await betrag.click();
    await expect(betrag).toHaveValue('');
    await expect(speichern).toBeDisabled();
    await betrag.fill('12,');
    await expect(speichern).toBeDisabled();
    await betrag.fill('12,50');
    await dialog.getByRole('button', { name: 'Datum auf dem Beleg' }).click();
    await expect(page.getByRole('dialog', { name: 'Datum auf dem Beleg auswählen' })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(betrag).toHaveValue('12,50');
    await designPruefung(page, info, 'task10-beleg', { primaerAktion: speichern });
    await expect(page.locator('input[type=number],input[type=date],select')).toHaveCount(0);
    await speichern.click();
    await expect.poll(() => s.gespeichert[0]?.body.betragBrutto).toBe(12.5);
    expect(native).toEqual([]);
});

test('Kasse zählen: Tab springt weiter, Kommastellen bei Geld höchstens zwei', async ({ page }, info) => {
    const s = await stubbeKasse(page, { bestand: 400 });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Weitere' }).click();
    await page.getByRole('menuitem', { name: 'Eigenes Geld eingelegt' }).click();
    const einlage = page.getByRole('dialog', { name: 'Eigenes Geld eingelegt' });
    await einlage.getByRole('textbox', { name: 'Betrag' }).fill('12,501');
    await expect(einlage.getByRole('button', { name: 'Speichern', exact: true })).toBeDisabled();
    await einlage.getByRole('textbox', { name: 'Betrag' }).fill('0,00');
    await expect(einlage.getByRole('button', { name: 'Speichern', exact: true })).toBeDisabled();
    await einlage.getByRole('textbox', { name: 'Betrag' }).fill('100');
    await einlage.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(einlage).toHaveCount(0);

    await page.getByRole('button', { name: 'Kasse zählen' }).click();
    const zaehlung = page.getByRole('dialog', { name: 'Kasse zählen' });
    const zweihundert = zaehlung.getByRole('textbox', { name: 'Anzahl 200 €' });
    await zweihundert.fill('2');
    await zaehlung.getByRole('textbox', { name: 'Anzahl 100 €' }).fill('1');
    await expect(zaehlung.getByText('keiner')).toBeVisible();
    await designPruefung(page, info, 'task10-zaehlung');
    await zaehlung.getByRole('button', { name: 'Zählung speichern' }).click();
    await expect(page.getByText('Zählung gespeichert. Die Kasse stimmt.')).toBeVisible();
    expect(s.gespeichert.map((g) => g.pfad)).toEqual(['/api/buchhaltung/kassenbuch/buchungen', '/api/buchhaltung/kassenbuch/zaehlungen']);
});

test('Viele Meldungen verschieben das Fenster nicht, Eingaben bleiben stehen', async ({ page }, info) => {
    await page.clock.install({ time: new Date('2026-12-10T09:00:00Z') });
    await stubbeKasse(page, {
        sonst: (route, pfad) => pfad === '/api/buchhaltung/kasse/einstellung' && route.request().method() === 'PUT'
            ? route.fulfill({ status: 500, contentType: 'application/json', body: JSON.stringify({ message: 'Das hat nicht geklappt. Versuch es gleich noch einmal.' }) }) : undefined,
    });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Weitere' }).click();
    await page.getByRole('menuitem', { name: 'Kassen-Einstellungen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Kassen-Einstellungen' });
    const minimum = dialog.getByRole('textbox', { name: 'Mindestbestand (€)' });
    await minimum.fill('50');
    await uebergaengeAusklingenLassen(page);
    const vorher = (await dialog.boundingBox())!;
    // Die Meldungen sollen waehrend der Messung nicht ablaufen.
    await page.clock.pauseAt(await page.evaluate(() => Date.now() + 1000));
    const meldungen = page.getByRole('region', { name: 'Meldungen' });
    const schliessen = meldungen.getByRole('button', { name: 'Meldung schließen' });
    for (let i = 1; i <= 4; i++) {
        await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
        await expect(schliessen).toHaveCount(i);
    }
    const rahmen = (await meldungen.boundingBox())!;
    const nachher = (await dialog.boundingBox())!;
    expect(rahmen.y).toBe(16);
    expect(rahmen.x + rahmen.width).toBe(page.viewportSize()!.width - 16);
    expect(rahmen.height).toBeLessThanOrEqual(Math.min(page.viewportSize()!.height * 0.25, 192));
    expect(await meldungen.evaluate((el) => el.scrollHeight > el.clientHeight)).toBe(true);
    expect(Math.abs(nachher.y - vorher.y)).toBeLessThanOrEqual(1);
    expect(Math.abs(nachher.height - vorher.height)).toBeLessThanOrEqual(1);

    await dialog.getByRole('button', { name: 'Fenster schließen', exact: true }).focus();
    await page.keyboard.press('Tab');
    await expect(meldungen).toBeFocused();
    await designPruefung(page, info, 'task10-kasseneinstellung');
    while (await schliessen.count()) await schliessen.last().click();
    await expect(meldungen).toBeHidden();
    await expect(minimum).toHaveValue('50');
    await expect(dialog).toBeVisible();
});
