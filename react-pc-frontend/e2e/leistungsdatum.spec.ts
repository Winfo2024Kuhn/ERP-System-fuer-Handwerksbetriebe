import type { Locator, Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { BEISPIEL_DOKUMENT, oeffneDokumentEditor, stubbeDokumentEditorApi, type AusgangsDokumentStand } from './hilfen/dokument-editor';
import { kopfAktion } from './hilfen/kopfleiste';

/**
 * Leistungsdatum im Dokumenteditor (Issue #567): Chip im Text, Summenzeile und
 * die Rückfrage vor dem Buchen. Die einzelnen Regeln prüfen die Vitest-Tests
 * (index.leistungsdatum, document-editor/leistung); hier zählen der echte
 * Ablauf und das Layout. Nur Dummy-Daten, /api ist gestubbt.
 */

const HEUTE_ISO = '2026-12-23';
const ZEITRAUM = '01.12.2026 bis 15.12.2026';
const textbaustein = (html: string) => JSON.stringify({ blocks: [{ id: 'text-1', type: 'TEXT', content: html }], globalRabatt: 0 });
const MIT_PLATZHALTER = textbaustein('<p>Leistungsdatum: {{LEISTUNGSDATUM}}. Zahlbar bis {{ZAHLUNGSZIEL}}.</p>');

const fuss = (page: Page) => page.getByTestId('summenzeile');
const fussKnopf = (page: Page) => fuss(page).getByRole('button', { name: /^Leistungsdatum:/ });

async function oeffne(page: Page, dokument: Partial<AusgangsDokumentStand> = {}) {
    // Feste Uhr: Dokumentdatum = heute, sonst fragt der Editor zusätzlich nach dem Datum oben.
    await page.clock.setFixedTime(new Date(`${HEUTE_ISO}T12:00:00+01:00`));
    const mitschrift = await stubbeDokumentEditorApi(page, { dokument: { datum: HEUTE_ISO, positionenJson: MIT_PLATZHALTER, ...dokument } });
    await oeffneDokumentEditor(page);
    return mitschrift;
}

/** Tippt ein Datum in die Datumsauswahl und schließt mit Enter ab. */
async function trageEin(page: Page, bereich: Locator, feld: string, datum: string) {
    await bereich.getByRole('button', { name: feld }).click();
    await page.getByLabel('Datum eingeben').fill(datum);
    await page.getByLabel('Datum eingeben').press('Enter');
    await expect(bereich.getByRole('button', { name: feld })).toHaveText(datum);
}

/** Nichts in der Summenzeile ragt in den Nachbarn oder aus dem Fenster. */
async function pruefeSummenzeile(page: Page) {
    const fehler = await fuss(page).evaluate(zeile => {
        const [links, rechts] = Array.from(zeile.children) as HTMLElement[];
        const sichtbar = Array.from(links.children).filter(e => (e as HTMLElement).offsetWidth > 0);
        const rahmen = sichtbar.map(e => ({ text: e.textContent ?? '', r: e.getBoundingClientRect() }));
        const befunde: string[] = [];
        rahmen.forEach(({ text, r }, i) => {
            if (i > 0 && rahmen[i - 1].r.right > r.left + 0.5) befunde.push(`„${text}“ liegt auf „${rahmen[i - 1].text}“`);
            if (r.right > rechts.getBoundingClientRect().left) befunde.push(`„${text}“ liegt auf den Beträgen`);
        });
        if (rechts.getBoundingClientRect().right > window.innerWidth) befunde.push('Beträge ragen aus dem Fenster');
        return befunde;
    });
    expect(fehler).toEqual([]);
}

test.use({ timezoneId: 'Europe/Berlin' });

test('Chip im Text: Zeitraum eintragen, Fehler am Feld, speichern', async ({ page }, testInfo) => {
    const mitschrift = await oeffne(page);
    const chip = page.locator('[data-leistungsdatum-chip]');
    await expect(chip).toHaveText('Datum wählen');
    await expect(fussKnopf(page)).toHaveText('Datum wählen');

    await chip.click();
    const auswahl = page.getByRole('dialog', { name: 'Leistungsdatum', exact: true });
    await designPruefung(page, testInfo, 'leistungsdatum-chip-popover', { primaerAktion: auswahl.getByRole('button', { name: 'Tag der Arbeit' }) });
    await auswahl.getByRole('button', { name: /^Mehr zu:/ }).click();
    await expect(page.getByText('Eine Stornorechnung übernimmt es.', { exact: false })).toBeInViewport();
    await designPruefung(page, testInfo, 'leistungsdatum-info');
    await page.keyboard.press('Escape');

    await auswahl.getByRole('radio', { name: 'Von – bis' }).click();
    await trageEin(page, auswahl, 'Beginn der Arbeiten', '15.12.2026');
    await trageEin(page, auswahl, 'Ende der Arbeiten', '01.12.2026');
    await expect(auswahl.getByText('Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.')).toBeVisible();
    await expect(chip).toHaveText('Datum wählen');
    await designPruefung(page, testInfo, 'leistungsdatum-fehler');

    await trageEin(page, auswahl, 'Beginn der Arbeiten', '01.12.2026');
    await trageEin(page, auswahl, 'Ende der Arbeiten', '15.12.2026');
    await expect(chip).toHaveText(ZEITRAUM);
    await expect(fussKnopf(page)).toHaveText(ZEITRAUM);
    await auswahl.getByRole('button', { name: 'Schließen' }).click();
    await expect(auswahl).toHaveCount(0);

    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect.poll(() => mitschrift.speicherAufrufe.at(-1)).toMatchObject({ leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-15' });
    expect(mitschrift.speicherAufrufe.at(-1)?.positionenJson).toContain('{{LEISTUNGSDATUM}}');
    await expect(page.getByText('Ungespeichert', { exact: true })).toBeHidden();
    await designPruefung(page, testInfo, 'leistungsdatum-eingetragen', { primaerAktion: fussKnopf(page) });
});

test('Summenzeile: voll belegt bleibt bei 1280, 1440 und größer alles lesbar', async ({ page }, testInfo) => {
    await oeffne(page, {
        typ: 'GUTSCHRIFT', dokumentNummer: 'GU-2026/12/00001', kundennummer: 'K-471100',
        betreff: 'Balkongeländer und Treppengeländer Musterstraße 12', zahlungszielTage: 14,
        leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-15',
        positionenJson: JSON.stringify({ blocks: [{ id: 's1', type: 'SERVICE', title: 'Geländer Stahl verzinkt', quantity: 1, unit: 'psch', price: 123456.78, fontSize: 10 }], globalRabatt: 10 }),
    });
    await expect(fuss(page).getByText('Brutto:')).toBeVisible();
    await expect(fussKnopf(page)).toHaveText(ZEITRAUM);
    await pruefeSummenzeile(page);
    await designPruefung(page, testInfo, 'leistungsdatum-summenzeile', { primaerAktion: fussKnopf(page) });

    const hoehe = page.viewportSize()!.height;
    await page.setViewportSize({ width: 1280, height: hoehe });
    await expect(fussKnopf(page)).toBeInViewport({ ratio: 1 });
    await pruefeSummenzeile(page);
    await fussKnopf(page).click();
    await expect(page.getByRole('dialog', { name: 'Leistungsdatum', exact: true })).toBeInViewport({ ratio: 1 });
    await testInfo.attach('summenzeile-1280', { body: await page.screenshot({ path: `test-results/design/leistungsdatum-summenzeile-1280--${testInfo.project.name}.png` }), contentType: 'image/png' });
});

test('Rechnung ohne Leistungsdatum: Rückfrage vor dem Buchen, erst speichern, dann buchen und PDF', async ({ page }, testInfo) => {
    const mitschrift = await oeffne(page, { positionenJson: textbaustein('<p>Vielen Dank für den Auftrag.</p>') });
    const ablauf: string[] = [];
    let kopfdaten: Record<string, unknown> = {};
    await page.route('**/api/ausgangs-dokumente/1/buchen', route => {
        ablauf.push(`buchen mit ${String(mitschrift.speicherAufrufe.at(-1)?.leistungsdatum)}`);
        return route.fulfill({
            status: 200, contentType: 'application/json',
            body: JSON.stringify({ ...BEISPIEL_DOKUMENT, ...mitschrift.speicherAufrufe.at(-1), gebucht: true }),
        });
    });
    await page.route('**/api/dokument-generator/pdf', route => {
        ablauf.push('pdf');
        kopfdaten = (route.request().postDataJSON() as { kopfdaten: Record<string, unknown> }).kopfdaten;
        return route.fulfill({ status: 200, contentType: 'application/pdf', body: Buffer.from('%PDF-1.4\n%%EOF') });
    });

    await kopfAktion(page, 'Versenden', /PDF herunterladen/);
    const dialog = page.getByRole('dialog', { name: 'PDF exportieren' });
    const frage = dialog.getByRole('radiogroup', { name: 'Wann wurde die Arbeit ausgeführt?' });
    await expect(frage.getByRole('radio', { name: 'Rechnungsdatum nehmen (23.12.2026)' })).toHaveAttribute('aria-checked', 'true');
    await expect(dialog.getByText(/^Das Leistungsdatum steht nur in der E-Rechnung/)).toBeVisible();
    const weiter = dialog.getByRole('button', { name: /Standard PDF/ });
    await designPruefung(page, testInfo, 'leistungsdatum-rueckfrage', { primaerAktion: weiter });

    await frage.getByRole('radio', { name: 'Datum eintragen' }).click();
    await expect(weiter).toBeDisabled();
    await dialog.getByRole('radio', { name: 'Von – bis' }).click();
    await trageEin(page, dialog, 'Beginn der Arbeiten', '01.12.2026');
    await trageEin(page, dialog, 'Ende der Arbeiten', '15.12.2026');
    await designPruefung(page, testInfo, 'leistungsdatum-rueckfrage-zeitraum', { primaerAktion: weiter });
    await weiter.click();
    await page.getByRole('dialog', { name: 'Dokument exportieren?' }).getByRole('button', { name: 'Exportieren & Buchen' }).click();

    await expect.poll(() => ablauf).toEqual(['buchen mit 2026-12-01', 'pdf']);
    expect(kopfdaten).toMatchObject({ leistungsDatum: '2026-12-01', leistungsDatumBis: '2026-12-15' });
    await expect(page.getByText('Gebucht', { exact: true })).toBeVisible();
    await expect(fuss(page).getByText(ZEITRAUM)).toBeVisible();
    await expect(fussKnopf(page)).toHaveCount(0);
});
