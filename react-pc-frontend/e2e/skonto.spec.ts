import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { oeffneDokumentEditor, stubbeDokumentEditorApi } from './hilfen/dokument-editor';
import { KEIN_SKONTO, SKONTO_JE_KUNDE, stubbeSkonto } from './hilfen/skonto';

/**
 * Skonto beim Kunden und auf der Rechnung (Issue #472). Einstellungen: einstellungen-nummern,
 * Geldeingang: offene-posten-bezahlt. /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */

const RECHNUNG = {
    datum: '2027-01-02',
    positionenJson: JSON.stringify({ blocks: [{ id: 's1', type: 'SERVICE', title: 'Geländer', quantity: 1, unit: 'Stk', price: 1000 }], globalRabatt: 0 }),
};
const fuss = (page: Page) => page.getByTestId('summenzeile');

test('Rechnung: Skonto einschalten, Vorschau mit letztem Tag, speichern und ins PDF', async ({ page }, info) => {
    const mitschrift = await stubbeDokumentEditorApi(page, { dokument: RECHNUNG, skonto: SKONTO_JE_KUNDE });
    await oeffneDokumentEditor(page);
    await fuss(page).getByRole('button', { name: 'Skonto: aus' }).click();

    const fenster = page.getByRole('dialog', { name: 'Skonto' });
    await fenster.getByRole('switch', { name: 'Skonto auf dieser Rechnung' }).click();
    await expect(fenster.getByTestId('skonto-vorschau')).toHaveText(/bis 12\.01\.2027: 1\.166,20\s€/);
    await designPruefung(page, info, 'skonto-rechnung-fenster', { primaerAktion: fenster.getByLabel('Skonto in Prozent') });

    // Falscher Wert: nichts davon kommt ins Dokument, auch nicht „10“ aus „100“.
    await fenster.getByLabel('Skonto in Prozent').fill('');
    await fenster.getByLabel('Skonto in Prozent').pressSequentially('100');
    await expect(fenster.getByRole('alert')).toContainText('bis 20');
    await fenster.getByRole('button', { name: 'Schließen' }).click();
    await expect(page.getByText(/^Skonto nicht übernommen\..*Es bleibt bei 2\s% in 10\sTagen\.$/).first()).toBeVisible();
    await designPruefung(page, info, 'skonto-rechnung-falscher-wert');
    await fuss(page).getByRole('button', { name: /^Skonto: 2\s% in 10\sTagen$/ }).click();
    const vorschau = page.waitForRequest(req => req.url().includes('/api/dokument-generator/preview')
        && (req.postDataJSON() as { kopfdaten?: { skontoProzent?: number } }).kopfdaten?.skontoProzent === 3);
    await fenster.getByLabel('Skonto in Prozent').fill('3');
    await expect(fenster.getByTestId('skonto-vorschau')).toHaveText(/1\.154,30\s€/);
    await fenster.getByRole('button', { name: 'Schließen' }).click();
    await expect(fuss(page).getByRole('button', { name: /^Skonto: 3\s% in 10\sTagen$/ })).toBeFocused();

    // Der Admin hat Skonto inzwischen ausgeschaltet: Der Satz des Servers steht im Toast, die Eingabe bleibt.
    const ablehnung = 'Skonto ist in den Einstellungen ausgeschaltet. Einschalten kann es nur ein Admin.';
    const lehneAb = (route: Route) => route.request().method() === 'PUT'
        ? route.fulfill({ status: 403, contentType: 'application/json', body: JSON.stringify({ message: ablehnung }) })
        : route.fallback();
    await page.route('**/api/ausgangs-dokumente/1', lehneAb);
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByRole('region', { name: 'Meldungen' }).getByText(`Speichern fehlgeschlagen: ${ablehnung}`).first()).toBeVisible();
    await expect(fuss(page).getByRole('button', { name: /^Skonto: 3\s% in 10\sTagen$/ })).toBeVisible();
    await designPruefung(page, info, 'skonto-rechnung-abgelehnt');
    await page.unroute('**/api/ausgangs-dokumente/1', lehneAb);

    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await vorschau;
    await expect(page.getByText('Ungespeichert', { exact: true })).toBeHidden();
    expect(mitschrift.speicherAufrufe.at(-1)).toMatchObject({ skontoAktiv: true, skontoProzent: 3, skontoTage: 10 });
    await designPruefung(page, info, 'skonto-rechnung-gespeichert');
});

test('Skonto in den Einstellungen ausgeschaltet: Entwurf mit Skonto lässt es abschalten und bis zum Speichern zurückholen', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...RECHNUNG, skontoProzent: 2, skontoTage: 10 }, skonto: KEIN_SKONTO });
    await oeffneDokumentEditor(page);
    await fuss(page).getByRole('button', { name: /^Skonto: 2/ }).click();
    const fenster = page.getByRole('dialog', { name: 'Skonto' });
    await expect(fenster).toContainText('Skonto ist in den Einstellungen ausgeschaltet.');
    await expect(fenster.getByLabel('Skonto in Prozent')).toBeDisabled();
    await designPruefung(page, info, 'skonto-rechnung-ausgeschaltet');

    await fenster.getByRole('switch').click();
    await expect(fuss(page).getByRole('button', { name: 'Skonto: aus' })).toBeVisible();
    await fenster.getByRole('switch').click();
    await expect(fuss(page).getByRole('button', { name: /^Skonto: 2/ })).toBeVisible();
    await fenster.getByRole('switch').click();
    await page.keyboard.press('Escape');
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(fuss(page).getByText('Skonto:')).toHaveCount(0);

    await page.getByRole('button', { name: 'Rückgängig', exact: true }).click();
    await expect(page.getByText(/deshalb kommt es nicht zurück/).first()).toBeVisible();
    await expect(fuss(page).getByText('Skonto:')).toHaveCount(0);
    await designPruefung(page, info, 'skonto-rueckgaengig-gesperrt');
});

test('Falsche Skonto-Eingabe offen, Klick auf „Speichern“: der Rest wird mit dem alten Skonto gespeichert', async ({ page }) => {
    const mitschrift = await stubbeDokumentEditorApi(page, { dokument: { ...RECHNUNG, skontoProzent: 2, skontoTage: 10 }, skonto: SKONTO_JE_KUNDE });
    await oeffneDokumentEditor(page);
    await fuss(page).getByRole('button', { name: /^Skonto: 2/ }).click();
    const feld = page.getByRole('dialog', { name: 'Skonto' }).getByLabel('Skonto in Prozent');
    await feld.fill('3');
    await feld.press('Enter');
    await feld.fill('100');
    // So lange hält ein Mensch die Maustaste; die Meldung darf sich dabei nicht über den Knopf legen.
    await page.getByRole('button', { name: 'Speichern', exact: true }).click({ delay: 300 });
    await expect.poll(() => mitschrift.speicherAufrufe.length).toBe(1);
    expect(mitschrift.speicherAufrufe[0]).toMatchObject({ skontoProzent: 3, skontoTage: 10 });
    await expect(page.getByText(/^Skonto nicht übernommen\..*Es bleibt bei 3/).first()).toBeVisible();
});

const mitText = (content: string) => JSON.stringify({
    blocks: [{ id: 's1', type: 'SERVICE', title: 'Geländer', quantity: 1, unit: 'Stk', price: 1000 }, { id: 't1', type: 'TEXT', content }], globalRabatt: 0,
});
const SATZ = '2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum';

test('Angebot: der Satz steht von selbst unter der Summe und ist nach dem Ausschalten weg', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...RECHNUNG, typ: 'ANGEBOT', dokumentNummer: 'AN-2027-001', skontoProzent: 2, skontoTage: 10 }, skonto: SKONTO_JE_KUNDE });
    await oeffneDokumentEditor(page);
    await expect(page.getByTestId('skonto-satz')).toHaveText(SATZ);
    await designPruefung(page, info, 'skonto-angebot-satz');

    await fuss(page).getByRole('button', { name: /^Skonto: 2/ }).click();
    const fenster = page.getByRole('dialog', { name: 'Skonto' });
    await expect(fenster.getByTestId('skonto-vorschau')).toHaveText(/^2\s% bei Zahlung in 10\sTagen ab Rechnungsdatum$/);
    await designPruefung(page, info, 'skonto-angebot-fenster');
    await fenster.getByRole('switch', { name: 'Skonto auf diesem Angebot' }).click();
    await expect(page.getByTestId('skonto-satz')).toHaveCount(0);
});

test('Platzhalter im Text: Chip statt Satz unter der Summe, Klick öffnet das Skonto', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...RECHNUNG, positionenJson: mitText('<p>Zahlbar bis {{ZAHLUNGSZIEL}}.</p><p>{{SKONTO}}</p>'), skontoProzent: 2, skontoTage: 10 }, skonto: SKONTO_JE_KUNDE });
    await oeffneDokumentEditor(page);
    const chip = page.locator('[data-skonto-chip="satz"]');
    await expect(chip).toHaveText('Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €');
    await expect(page.getByTestId('skonto-satz')).toHaveCount(0);
    await chip.click();
    await page.getByRole('dialog', { name: 'Skonto' }).getByRole('switch').click();
    await expect(chip).toHaveText('kein Skonto');
    await designPruefung(page, info, 'skonto-platzhalter');
});

test('Hinweis bei von Hand geschriebenem Skonto', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...RECHNUNG, positionenJson: mitText('<p>Bei Zahlung in 10 Tagen 2 % Skonto.</p>'), skontoProzent: 2, skontoTage: 10 }, skonto: SKONTO_JE_KUNDE });
    await oeffneDokumentEditor(page);
    await expect(page.getByText(/^Im Text steht von Hand geschriebenes Skonto\./)).toBeVisible();
    await designPruefung(page, info, 'skonto-von-hand');
});

test('Hinweis bei „ohne Abzug“ neben Skonto', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { ...RECHNUNG, positionenJson: mitText('<p>Zahlbar innerhalb von 14 Tagen netto ohne Abzug.</p>'), skontoProzent: 2, skontoTage: 10 }, skonto: SKONTO_JE_KUNDE });
    await oeffneDokumentEditor(page);
    const hinweis = page.getByText(/^Im Text steht „ohne Abzug“, hier gibt es aber 2\s% Skonto\./);
    await expect(hinweis).toBeVisible();
    await designPruefung(page, info, 'skonto-ohne-abzug');
    await fuss(page).getByRole('button', { name: /^Skonto: 2/ }).click();
    await page.getByRole('dialog', { name: 'Skonto' }).getByRole('switch').click();
    await expect(hinweis).toBeHidden();
});

test('Zugesagtes Skonto: weniger fragt nach, warnt dauerhaft und lässt sich wieder übernehmen', async ({ page }, info) => {
    const mitschrift = await stubbeDokumentEditorApi(page, {
        dokument: { ...RECHNUNG, skontoProzent: 2, skontoTage: 10, skontoZusage: { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 } },
        skonto: SKONTO_JE_KUNDE,
    });
    await oeffneDokumentEditor(page);
    const oeffnen = () => fuss(page).getByRole('button', { name: /^Skonto: / }).click();
    const fenster = page.getByRole('dialog', { name: 'Skonto' });
    const frage = page.getByText('Zugesagtes Skonto ändern?');

    await oeffnen();
    await expect(fenster).toContainText(/Zugesagt im Angebot AN-2027-001: 2\s%, 10\sTage/);
    await designPruefung(page, info, 'skonto-zusage-fenster');
    await fenster.getByLabel('Tage für Skonto').fill('7');
    await expect(frage).toBeHidden();
    await fenster.getByRole('button', { name: 'Schließen' }).click();
    await expect(page.getByRole('button', { name: 'Zusage behalten' })).toBeFocused();
    await designPruefung(page, info, 'skonto-zusage-frage');
    await page.getByRole('button', { name: 'Zusage behalten' }).click();
    await expect(frage).toBeHidden();
    await expect(fuss(page).getByRole('button', { name: /^Skonto: 2\s% in 10\sTagen$/ })).toBeVisible();

    await oeffnen();
    await fenster.getByRole('switch').click();
    await page.getByRole('button', { name: 'Trotzdem ändern' }).click();
    const warnung = page.getByText(/^Weniger Skonto als im Angebot AN-2027-001 zugesagt/);
    await expect(warnung).toBeVisible();
    await page.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect.poll(() => mitschrift.speicherAufrufe.length).toBe(1);
    expect(mitschrift.speicherAufrufe[0]).toMatchObject({ skontoAktiv: false, skontoAbweichungBestaetigt: true });
    await expect(warnung).toBeVisible();
    await designPruefung(page, info, 'skonto-zusage-weniger');

    await page.getByRole('button', { name: 'Zusage übernehmen' }).click();
    await expect(warnung).toBeHidden();
    await expect(fuss(page).getByRole('button', { name: /^Skonto: 2\s% in 10\sTagen$/ })).toBeVisible();
});

const json = (route: Route, body: unknown) => route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });

async function stubbeKunde(page: Page) {
    const gespeichert: Record<string, unknown>[] = [];
    let kunde: Record<string, unknown> = {
        id: 7, kundennummer: '1007', name: 'Max Mustermann', zahlungsziel: 14, kundenEmails: ['max@example.com'],
        skontoRegel: 'STANDARD', skontoProzent: null, skontoTage: null, emailAnzahl: 0, projekte: [], anfragen: [], geschaeftsdokumente: [], notizen: [],
        statistik: { projektAnzahl: 0, anfrageAnzahl: 0, emailAdresseAnzahl: 1, gesamtUmsatz: 0, gesamtErgebnis: 0 },
    };
    await page.route('**/api/**', (route) => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.admin', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (pfad === '/api/kunden') return json(route, { kunden: [], gesamt: 0 });
        if (pfad === '/api/kunden/7') {
            if (route.request().method() === 'PUT') {
                const body = route.request().postDataJSON() as Record<string, unknown>;
                gespeichert.push(body);
                kunde = { ...kunde, ...body };
            }
            return json(route, kunde);
        }
        return json(route, []);
    });
    return gespeichert;
}

test('Kunde: eigenes Skonto eintragen und in der Akte sehen', async ({ page }, info) => {
    const gespeichert = await stubbeKunde(page);
    await stubbeSkonto(page, SKONTO_JE_KUNDE);
    await page.goto('/kunden?kundeId=7');
    await expect(page.getByText(/^2\s% in 10\sTagen$/)).toBeVisible();
    await designPruefung(page, info, 'skonto-kundenakte');

    await page.getByRole('button', { name: /Bearbeiten/ }).click();
    await page.getByRole('combobox', { name: 'Skonto' }).click();
    await page.getByRole('option', { name: 'Eigenes Skonto' }).click();
    const speichern = page.getByRole('button', { name: 'Speichern' });
    await speichern.click();
    await expect(page.getByText('Trag beim Skonto Prozent und Tage ein.')).toBeVisible();
    await page.getByLabel('Skonto in Prozent').fill('2,5');
    await page.getByLabel('Tage für Skonto').fill('8');
    await page.getByLabel('Tage für Skonto').scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'skonto-kunde-eigenes');
    await speichern.click();
    await expect(page.getByText(/^2,5\s% in 8\sTagen$/)).toBeVisible();
    expect(gespeichert).toHaveLength(1);
    expect(gespeichert[0]).toMatchObject({ skontoRegel: 'EIGENES', skontoProzent: 2.5, skontoTage: 8 });
});

test('Kunde: für alle gleich festgelegt ist beim Kunden gesperrt', async ({ page }, info) => {
    await stubbeKunde(page);
    await stubbeSkonto(page, { modus: 'FUER_ALLE', prozent: 2, tage: 10 });
    await page.goto('/kunden?kundeId=7');
    await page.getByRole('button', { name: /Bearbeiten/ }).click();
    await page.getByText('Für alle Kunden gleich festgelegt. Ändern kann das nur ein Admin in den Einstellungen.').scrollIntoViewIfNeeded();
    await expect(page.getByRole('combobox', { name: 'Skonto' })).toHaveCount(0);
    await expect(page.getByRole('link', { name: 'Skonto in den Einstellungen' })).toHaveAttribute('href', '/einstellungen#nummern/skonto');
    await designPruefung(page, info, 'skonto-kunde-gesperrt');
});
