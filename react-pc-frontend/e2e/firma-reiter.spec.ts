import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { abstandFusszeileUnten } from './hilfen/einstellungen';
import { firmaThema, JAHR, stubbeFirma } from './hilfen/firma';

// Seite „Firma“: Reiter oben, Themen links, rechts genau ein Thema. Dazu die Rückfrage bei
// Ungespeichertem und der Steuerberater-Dialog (Ladezustand, Schalter, Freemail-Hinweis, Prüfung).

const FORMULARE = [
    ['firma', 'anschrift', 'Name und Anschrift'],
    ['firma', 'kontakt', 'Kontakt'],
    ['firma', 'logo', 'Logo und Firmenfarbe'],
    ['firma', 'steuer', 'Steuer'],
    ['firma', 'bank', 'Bankverbindung'],
    ['firma', 'mahnverfahren', 'Mahnverfahren'],
    ['unfallversicherung', 'gewerk', 'Gewerk und Satz'],
] as const;

async function passtAufDenSchirm(page: Page) {
    const ueberhang = await page.evaluate(() => Math.max(...[document.documentElement, document.querySelector('main')]
        .map(el => (el ? el.scrollHeight - el.clientHeight : 0))));
    expect(ueberhang, 'Seite muss ohne Scrollen passen').toBeLessThanOrEqual(0);
}

for (const [reiter, thema, titel] of FORMULARE) {
    test(`Firma: „${titel}“ passt ohne Scrollen auf den Schirm`, async ({ page }, testInfo) => {
        await stubbeFirma(page, { logoDateiname: 'logo.png' });
        await page.goto(`/firma?reiter=${reiter}&unterreiter=${thema}`);
        await expect(page.getByRole('heading', { name: titel, exact: true })).toBeVisible();
        await expect(firmaThema(page, new RegExp(`^${titel}`))).toHaveAttribute('aria-current', 'true');
        await expect(page.getByText('Alles gespeichert')).toBeVisible();
        // Die Feiertage kommen verzögert nach und brauchen auch Platz.
        if (thema === 'anschrift') await expect(page.getByRole('button', { name: /^Feiertage / })).toBeVisible();
        await designPruefung(page, testInfo, `firma-${thema}`, { primaerAktion: page.getByRole('button', { name: 'Speichern', exact: true }) });
        await passtAufDenSchirm(page);
    });
}

test('Firma: Speichern-Leiste klebt bei aufgeklappten Feiertagen bündig am unteren Rand', async ({ page }) => {
    // Niedriges Fenster, damit die Karte auf jeder Breite länger ist als der Schirm.
    await page.setViewportSize({ width: page.viewportSize()!.width, height: 800 });
    await stubbeFirma(page);
    await page.goto('/firma?reiter=firma&unterreiter=anschrift');
    await page.getByRole('button', { name: /^Feiertage / }).click();
    await expect(page.getByText('Feiertag 1', { exact: true })).toBeVisible();
    await expect.poll(() => abstandFusszeileUnten(page)).toBe(0);
});

test('Firma: „Prüfpaket“ passt ohne Scrollen auf den Schirm', async ({ page }, testInfo) => {
    await stubbeFirma(page);
    await page.goto('/firma?reiter=steuerpruefung&unterreiter=pruefpaket');
    await expect(page.getByText('1.248 Audit-Einträge')).toBeVisible();
    await designPruefung(page, testInfo, 'firma-pruefpaket', { primaerAktion: page.getByRole('button', { name: 'Prüfpaket herunterladen (ZIP)' }) });
    await passtAufDenSchirm(page);
});

test('Firma: Themen- und Reiterwechsel stehen in der Adresse, Neuladen bleibt beim Thema', async ({ page }) => {
    await stubbeFirma(page);
    await page.goto('/firma');
    await expect(page.getByRole('textbox', { name: 'Firmenname *' })).toHaveValue('Mustermann Metallbau GmbH');
    await firmaThema(page, /^Bankverbindung/).click();
    await expect(page).toHaveURL(/\?reiter=firma&unterreiter=bank$/);
    await expect(page.getByRole('textbox', { name: 'IBAN' })).toBeVisible();
    await page.getByRole('tab', { name: 'Lohn-Stammdaten' }).click();
    await firmaThema(page, /^SV-Sätze/).click();
    await expect(page.getByRole('row', { name: /^Krankenversicherung/ })).toContainText('14,60');
    await page.reload();
    await expect(page.getByRole('heading', { name: 'SV-Sätze' })).toBeVisible();
});

test('Firma: Ungespeichertes fragt vor dem Wechsel und wird nur auf Wunsch verworfen', async ({ page }, testInfo) => {
    const server = await stubbeFirma(page);
    await page.goto('/firma');
    const ort = page.getByRole('textbox', { name: 'Ort', exact: true });
    await ort.fill('Musterstadt');
    await expect(page.getByText('Ungespeicherte Änderungen')).toBeVisible();

    await firmaThema(page, /^Steuer/).click();
    const frage = page.getByRole('dialog', { name: 'Änderungen verwerfen?' });
    await expect(frage).toBeVisible();
    await designPruefung(page, testInfo, 'firma-rueckfrage', { primaerAktion: frage.getByRole('button', { name: 'Verwerfen' }) });
    await frage.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(ort).toHaveValue('Musterstadt');

    await page.getByRole('tab', { name: 'Steuerprüfung' }).click();
    await frage.getByRole('button', { name: 'Verwerfen' }).click();
    await expect(page.getByRole('heading', { name: 'Prüfpaket' })).toBeVisible();
    await page.getByRole('tab', { name: 'Firmendaten' }).click();
    await expect(ort).toHaveValue('Würzburg');

    await ort.fill('Musterdorf');
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Firmendaten gespeichert.')).toBeVisible();
    await firmaThema(page, /^Kontakt/).click();
    await expect(page.getByRole('textbox', { name: 'Telefon' })).toBeVisible();
    expect(server.gespeichert.map(f => f.ort)).toEqual(['Musterdorf']);
});

test('Firma: Logo hochladen wirkt sofort und gilt nicht als ungespeichert', async ({ page }) => {
    const server = await stubbeFirma(page);
    await page.goto('/firma?reiter=firma&unterreiter=logo');
    await expect(page.getByText('Kein Logo hinterlegt')).toBeVisible();
    await page.getByLabel('Logo-Datei auswählen').setInputFiles({ name: 'logo.png', mimeType: 'image/png', buffer: Buffer.from('Test') });
    await expect(page.getByText('Firmenlogo gespeichert.')).toBeVisible();
    await expect(page.getByRole('img', { name: 'Firmenlogo' })).toBeVisible();
    await expect(page.getByText('Alles gespeichert')).toBeVisible();
    await firmaThema(page, /^Kontakt/).click();
    await expect(page.getByRole('textbox', { name: 'Telefon' })).toBeVisible();
    await expect(firmaThema(page, /^Logo und Firmenfarbe/)).toContainText('Logo hinterlegt');
    expect(server.gespeichert).toHaveLength(0);
});

test('Firma: im schmalen Fenster wird das Verzeichnis zur Auswahl', async ({ page }, testInfo) => {
    await page.setViewportSize({ width: 900, height: 900 });
    await stubbeFirma(page);
    await page.goto('/firma?reiter=firma&unterreiter=mahnverfahren');
    await expect(page.getByRole('navigation', { name: /^Themen: / })).toBeHidden();
    await expect(page.getByRole('switch', { name: 'Automatisch mahnen' })).toBeChecked();
    await designPruefung(page, testInfo, 'firma-schmal');
    await page.getByRole('combobox', { name: 'Themen: Firmendaten' }).click();
    await page.getByRole('option', { name: 'Kontakt' }).click();
    await expect(page.getByRole('textbox', { name: 'Telefon' })).toBeVisible();
    await expect(page).toHaveURL(/unterreiter=kontakt$/);
});

test('Firma: Steuerberater mit Lohnabrechnungen und BWA', async ({ page }, testInfo) => {
    const server = await stubbeFirma(page);
    await page.goto('/firma');
    await page.getByRole('tab', { name: 'Steuerberater 1' }).click();
    await expect(page.getByRole('heading', { name: 'Kanzlei Mustermann' })).toBeVisible();
    await designPruefung(page, testInfo, 'firma-reiter-steuerberater', { primaerAktion: page.getByRole('button', { name: 'Neuer Steuerberater' }) });

    await firmaThema(page, 'Lohnabrechnungen im System').click();
    await expect(page.getByText('Max Mustermann')).toBeVisible();
    await expect(page.getByText('1 Lohnabrechnung gefunden')).toBeVisible();
    await designPruefung(page, testInfo, 'firma-reiter-lohnabrechnungen');
    expect(server.lohnSuchen).toContain(`?jahr=${JAHR}&seite=0&groesse=25`);
    await page.getByLabel('Monat').click();
    await page.getByRole('option', { name: 'März' }).click();
    await expect.poll(() => server.lohnSuchen).toContain(`?jahr=${JAHR}&monat=3&seite=0&groesse=25`);
    await page.getByRole('button', { name: /^PDF ansehen/ }).click();
    await expect(page.getByRole('dialog', { name: /^Lohnabrechnung Max Mustermann/ })).toBeVisible();
    await page.keyboard.press('Escape');

    await firmaThema(page, 'BWA / Auswertungen').click();
    await expect(page.getByRole('button', { name: new RegExp(`BWA Februar ${JAHR}`) })).toBeVisible();
    await designPruefung(page, testInfo, 'firma-reiter-bwa');
});

test('Firma: Steuerberater anlegen mit Erklärung, Freemail-Hinweis und Prüfung der E-Mail', async ({ page }, testInfo) => {
    const server = await stubbeFirma(page);
    await page.goto('/firma?reiter=steuerberater');
    await page.getByRole('button', { name: 'Neuer Steuerberater' }).click();
    const dialog = page.getByRole('dialog', { name: 'Neuer Steuerberater' });
    await dialog.getByRole('button', { name: 'Ansprechpartner hinzufügen' }).click();
    await expect(dialog.getByText('Ansprechpartner 1')).toBeVisible();
    await designPruefung(page, testInfo, 'firma-steuerberater-dialog', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });

    // Erklärung am Schalter: geöffnet, nichts abgeschnitten.
    await dialog.getByRole('button', { name: 'Mehr zu: Andere E-Mail-Adressen der Kanzlei' }).click();
    const info = page.getByRole('dialog', { name: 'Andere E-Mail-Adressen der Kanzlei' });
    await expect(info.getByText('Ausgeschaltet werden nur die Haupt-E-Mail und die weiteren E-Mail-Adressen ausgewertet.', { exact: false })).toBeVisible();
    await expect(info.getByText('Bei Adressen von gmx.de, web.de, gmail.com, t-online.de', { exact: false })).toBeVisible();
    await designPruefung(page, testInfo, 'firma-steuerberater-dialog-info');
    await page.keyboard.press('Escape');
    await expect(info).toBeHidden();

    await dialog.getByRole('button', { name: 'Ansprechpartner 1 entfernen' }).click();
    await dialog.getByLabel('Name', { exact: true }).fill('Kanzlei Musterfrau');
    const hauptEmail = dialog.getByLabel(/^Haupt-E-Mail/);
    const schalter = dialog.getByRole('switch', { name: 'Auch andere E-Mail-Adressen der Kanzlei erkennen' });
    const freemailHinweis = dialog.getByText('Die Haupt-E-Mail liegt bei einem freien Anbieter.', { exact: false });

    // Freemail-Haupt-E-Mail: Hinweis unter dem Schalter, verschwindet beim Ausschalten.
    await hauptEmail.fill('max.mustermann@gmx.de');
    await expect(schalter).toBeChecked();
    await expect(freemailHinweis).toBeVisible();
    await designPruefung(page, testInfo, 'firma-steuerberater-dialog-freemail', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    await schalter.uncheck();
    await expect(freemailHinweis).toBeHidden();

    // Falsch geschriebene Haupt-E-Mail: Fehlermeldung, nichts wird gesendet.
    await hauptEmail.fill('max@');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Die Haupt-E-Mail sieht nicht richtig aus, bitte prüfen (Beispiel: name@kanzlei.de).')).toBeVisible();
    await expect(dialog).toBeVisible();
    expect(server.aufrufe.filter(a => /^(POST|PUT) \/api\/firma\/steuerberater/.test(a))).toHaveLength(0);

    await hauptEmail.fill('kanzlei@example.org');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Steuerberater gespeichert.')).toBeVisible();
    await expect(dialog).toBeHidden();

    expect(server.aufrufe.filter(a => a === 'POST /api/firma/steuerberater')).toHaveLength(1);
    expect(server.aufrufe.filter(a => a.startsWith('PUT /api/firma/steuerberater'))).toHaveLength(0);
});
