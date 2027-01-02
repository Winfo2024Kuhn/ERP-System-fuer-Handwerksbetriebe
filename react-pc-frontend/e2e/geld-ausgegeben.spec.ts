import { belegBild } from './hilfen/belegBild';
import { designPruefung } from './hilfen/design';
import { stubbeKasse } from './hilfen/kasse';
import { inhalt } from './hilfen/seite';
import { expect, test } from './hilfen/test';
import { tippflaechenGrossGenug } from './hilfen/tippflaechen';

/** Barausgabe und die übrigen Bargeld-Vorgänge: Angaben, „Danach in der Kasse“, speichern, Rückmeldung. */

test('Geld ausgegeben: von der leeren Eingabe bis zur neuen Zeile im Kassenbuch', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    const s = await stubbeKasse(page);
    await page.goto('/kasse');
    const start = page.getByRole('button', { name: 'Geld ausgegeben' });
    await expect(inhalt(page).getByText('Im Dezember 2026 gibt es noch keine Buchung.')).toBeVisible();
    await designPruefung(page, info, 'kasse-leerer-monat', { primaerAktion: start });
    await start.click();
    const dialog = page.getByRole('dialog', { name: 'Geld ausgegeben' });
    const speichern = dialog.getByRole('button', { name: 'Speichern', exact: true });
    await expect(speichern).toBeDisabled();
    await dialog.getByRole('textbox', { name: 'Betrag' }).fill('47,60');
    await expect(dialog.getByTestId('danach')).toHaveText(/252,40\s€/);
    await expect(dialog.getByText('Wähl aus, wofür das Geld war.')).toBeVisible();
    await dialog.getByRole('button', { name: 'Wofür war das?' }).click();
    await page.getByRole('option', { name: /Werkzeug und Kleinteile/ }).click();
    await dialog.getByRole('button', { name: 'Für welches Projekt oder welche Kostenstelle?', exact: true }).click();
    await page.getByRole('option', { name: /Treppe Beispielweg/ }).click();
    await dialog.getByRole('textbox', { name: 'Wo gekauft?' }).fill('Baumarkt Beispiel');
    await dialog.locator('input[type=file]').setInputFiles({ name: 'bon.png', mimeType: 'image/png', buffer: belegBild() });
    await expect(dialog.getByText('bon.png')).toBeVisible();
    await expect(speichern).toBeEnabled();
    await designPruefung(page, info, 'geld-ausgegeben-ausgefuellt', { primaerAktion: speichern });
    await speichern.click();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByText(/Ausgabe gespeichert\./)).toBeVisible();
    await expect(inhalt(page).getByRole('table', { name: 'Kassenbuch' }).getByRole('button', { name: 'Werkzeug und Kleinteile' })).toBeVisible();
    await expect(inhalt(page).getByRole('region', { name: 'Kassenstand' })).toContainText(/252,40\s€/);
    expect(s.gespeichert[0].body).toMatchObject({ art: 'GELD_AUSGEGEBEN', belegDatum: '2026-12-10', betragBrutto: 47.6, mwstSatz: 19, sachkontoId: 2, projektId: 11, keinBelegVorhanden: false });
});

test('Ohne Bon: Grund ist Pflicht, die Mehrwertsteuer entfällt', async ({ page }, info) => {
    const s = await stubbeKasse(page);
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Geld ausgegeben' }).click();
    const dialog = page.getByRole('dialog', { name: 'Geld ausgegeben' });
    await dialog.getByRole('textbox', { name: 'Betrag' }).fill('5');
    await dialog.getByRole('button', { name: 'Wofür war das?' }).click();
    await page.getByRole('option', { name: /Bürobedarf/ }).click();
    await dialog.getByRole('textbox', { name: 'Wo gekauft?' }).fill('Parkplatz Beispiel');
    await dialog.getByRole('button', { name: 'Kein Bon da', exact: true }).click();
    await expect(dialog.getByText('Schreib kurz dazu, warum der Bon fehlt.')).toBeVisible();
    await expect(dialog.getByText('Mehrwertsteuer auf dem Bon')).toHaveCount(0);
    await dialog.getByRole('textbox', { name: /Warum/ }).fill('Automat gibt keinen Bon');
    await designPruefung(page, info, 'geld-ausgegeben-ohne-bon', { primaerAktion: dialog.getByRole('button', { name: 'Speichern', exact: true }) });
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    expect(s.gespeichert[0].body).toMatchObject({ keinBelegVorhanden: true, grundOhneBeleg: 'Automat gibt keinen Bon', mwstSatz: null });
});

test('Zu wenig Bargeld: sagt, wie viel fehlt, und legt es ein, ohne die Eingaben zu verlieren', async ({ page }, info) => {
    const s = await stubbeKasse(page, { bestand: 30 });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Geld ausgegeben' }).click();
    const dialog = page.getByRole('dialog', { name: 'Geld ausgegeben' });
    await dialog.getByRole('textbox', { name: 'Betrag' }).fill('50');
    await dialog.getByRole('textbox', { name: 'Wo gekauft?' }).fill('Baumarkt Beispiel');
    await expect(dialog.getByText('Erst muss genug Bargeld in der Kasse sein.')).toBeVisible();
    await designPruefung(page, info, 'geld-ausgegeben-zu-wenig');
    await dialog.getByRole('button', { name: 'Eigenes Geld einlegen' }).click();
    const einlage = page.getByRole('dialog', { name: 'Eigenes Geld eingelegt' });
    await expect(einlage.getByRole('textbox', { name: 'Betrag' })).toHaveValue('20');
    await einlage.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(einlage).toHaveCount(0);
    await expect(dialog.getByRole('textbox', { name: 'Wo gekauft?' })).toHaveValue('Baumarkt Beispiel');
    await expect(dialog.getByTestId('danach')).toHaveText(/0,00\s€/);
    expect(s.gespeichert[0].body).toMatchObject({ art: 'EIGENES_GELD_EINGELEGT', betragBrutto: 20 });
});

test('Geld eingenommen: Rechnung des Kunden wählen, Betrag kommt mit', async ({ page }, info) => {
    const s = await stubbeKasse(page, { sonst: (route, pfad) => pfad.endsWith('/offene-ausgangsrechnungen') ? route.fulfill({ json: [{ id: 7, dokumentNummer: 'RE-2026-7', kundeName: 'Max Mustermann', datum: '2026-12-01', bruttoBetrag: 119 }] }) : undefined });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Geld eingenommen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Geld eingenommen' });
    await designPruefung(page, info, 'geld-eingenommen');
    await dialog.getByRole('radio', { name: /RE-2026-7/ }).click();
    await expect(dialog.getByTestId('danach')).toHaveText(/419,00\s€/);
    await dialog.getByRole('textbox', { name: 'Von wem?' }).fill('Max Mustermann');
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    expect(s.gespeichert[0].body).toMatchObject({ art: 'GELD_EINGENOMMEN', ausgangsrechnungId: 7, betragBrutto: 119 });
});

test('Geld eingenommen: Barzahlung mit Skonto, dann ein kleinerer Betrag mit erlassenem Rest', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2027-01-11T10:00:00'));
    const rechnung = { id: 7, dokumentNummer: 'RE-2027-007', kundeName: 'Max Mustermann', datum: '2027-01-02', bruttoBetrag: 1190, offenerBetrag: 1190, skontoProzent: 2, skontoTage: 10, skontoFrist: '2027-01-12', skontoBetrag: 23.8 };
    const s = await stubbeKasse(page, { sonst: (route, pfad) => pfad.endsWith('/offene-ausgangsrechnungen') ? route.fulfill({ json: [rechnung] }) : undefined });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Geld eingenommen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Geld eingenommen' });
    const speichern = dialog.getByRole('button', { name: 'Speichern', exact: true });
    await dialog.getByRole('radio', { name: /RE-2027-007/ }).click();
    await expect(dialog.getByTestId('erwarteter-betrag')).toHaveText(/1\.166,20\s€/);
    await expect(dialog.getByText(/− 2\s% Skonto 23,80\s€, Frist bis 12\.01\.2027/)).toBeVisible();
    await expect(dialog.getByTestId('danach')).toHaveText(/1\.466,20\s€/);
    await designPruefung(page, info, 'geld-eingenommen-skonto', { primaerAktion: speichern });

    await dialog.getByRole('button', { name: 'Anderer Betrag' }).click();
    await dialog.getByRole('textbox', { name: 'Wie viel hast du bekommen?' }).fill('1100');
    await expect(dialog.getByText(/^Es fehlen 90,00\s€\.$/)).toBeVisible();
    await expect(speichern).toBeDisabled();
    await expect(dialog.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' })).toBeInViewport({ ratio: 1 });
    await expect(dialog.getByText('War das nur eine Anzahlung', { exact: false })).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'geld-eingenommen-rest');
    await dialog.getByRole('button', { name: 'Mit Skonto' }).click();
    await speichern.click();
    await expect(dialog).toHaveCount(0);
    await expect(page.getByText(/RE-2027-007 ist bezahlt, 1\.166,20\s€ bar bekommen\./)).toBeVisible();
    expect(s.gespeichert[0].body).toMatchObject({ ausgangsrechnungId: 7, betragBrutto: 1166.2, belegDatum: '2027-01-11', restErlassen: false });

    await page.getByRole('button', { name: 'Geld eingenommen' }).click();
    await dialog.getByRole('radio', { name: /RE-2027-007/ }).click();
    await dialog.getByRole('button', { name: 'Anderer Betrag' }).click();
    await dialog.getByRole('textbox', { name: 'Wie viel hast du bekommen?' }).fill('1100');
    await dialog.getByRole('checkbox', { name: 'Den Rest verlange ich nicht mehr' }).check();
    await speichern.click();
    await expect(dialog).toHaveCount(0);
    expect(s.gespeichert[1].body).toMatchObject({ betragBrutto: 1100, restErlassen: true });
});

for (const [eintrag, art] of [['Geld von der Bank geholt', 'VON_BANK_GEHOLT'], ['Geld zur Bank gebracht', 'ZUR_BANK_GEBRACHT'], ['Eigenes Geld eingelegt', 'EIGENES_GELD_EINGELEGT'], ['Geld privat entnommen', 'GELD_PRIVAT_ENTNOMMEN']]) {
    test(`Weitere: ${eintrag}`, async ({ page }) => {
        const s = await stubbeKasse(page);
        await page.goto('/kasse');
        await page.getByRole('button', { name: 'Weitere', exact: true }).click();
        await page.getByRole('menuitem', { name: eintrag }).click();
        const dialog = page.getByRole('dialog', { name: eintrag });
        await dialog.getByRole('textbox', { name: 'Betrag' }).fill('12,50');
        await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
        await expect(dialog).toHaveCount(0);
        expect(s.gespeichert[0].body).toMatchObject({ art, betragBrutto: 12.5 });
    });
}

test('Handy: Geld ausgegeben', async ({ page }, info) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await stubbeKasse(page);
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Geld ausgegeben' }).click();
    const speichern = page.getByRole('dialog', { name: 'Geld ausgegeben' }).getByRole('button', { name: 'Speichern', exact: true });
    await designPruefung(page, info, 'geld-ausgegeben-handy', { primaerAktion: speichern });
    await tippflaechenGrossGenug(page.getByRole('dialog', { name: 'Geld ausgegeben' }));
});
