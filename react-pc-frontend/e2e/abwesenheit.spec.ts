import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { abwesenheit, datumTippen, klickZaehler, stubbeAbwesenheit } from './hilfen/abwesenheit';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/**
 * Reiter „Abwesenheit“: einstellen, ausschalten, Vorschlag der Glocke, alle Benutzer
 * und Firmenurlaub. Backend gestubbt, nur Dummy-Daten (DSGVO).
 */

const SEITE = '/email-einstellungen?reiter=abwesenheit';
const knopf = (page: Page, name: string) => inhalt(page).getByRole('button', { name, exact: true });
const vorschau = (page: Page) => inhalt(page).getByRole('region', { name: 'Vorschau' });

test('Neue Abwesenheit: nur Von und Bis, in vier Klicks gespeichert', async ({ page }, info) => {
    const stub = await stubbeAbwesenheit(page, { firmenurlaub: { von: '2026-12-23', bis: '2027-01-06', status: 'GEPLANT' } });
    await page.goto(SEITE);
    await expect(inhalt(page).getByText('Keine Abwesenheit eingestellt')).toBeVisible();
    await designPruefung(page, info, 'abwesenheit-leer', { primaerAktion: knopf(page, 'Neue Abwesenheit') });

    const klicks = await klickZaehler(page);
    await knopf(page, 'Neue Abwesenheit').click();
    await datumTippen(page, 'Von', '23.12.2026');
    await datumTippen(page, 'Bis', '10.01.2027');
    await expect(inhalt(page).getByText('19 Tage, ab 11.01.2027 bist du wieder da')).toBeVisible();
    await expect(vorschau(page)).toContainText('Ich bin vom 23.12.2026 bis 10.01.2027 nicht erreichbar');
    await expect(inhalt(page).getByText('{{')).toHaveCount(0);
    await designPruefung(page, info, 'abwesenheit-formular', { primaerAktion: knopf(page, 'Speichern') });

    await knopf(page, 'Speichern').click();
    await expect(page.getByText('Abwesenheit gespeichert.')).toBeVisible();
    expect(await klicks()).toBe(4);
    expect(stub.geschrieben).toEqual([{ weg: 'POST /meine', body: expect.objectContaining({ id: null, von: '2026-12-23', bis: '2027-01-10', aktiv: true, signaturAnhaengen: true }) }]);
    expect(stub.geschrieben[0].body!.nachricht).toContain('vom {{start}} bis {{ende}}');
    await expect(inhalt(page).getByText('Antwortet automatisch vom 23.12.2026 bis 10.01.2027')).toBeVisible();
});

test('Laufende Abwesenheit mit einem Klick ausschalten und rückgängig machen', async ({ page }, info) => {
    const stub = await stubbeAbwesenheit(page, {
        eintraege: [abwesenheit({ von: '2026-11-28', bis: '2026-12-06' }), abwesenheit({ id: 22, von: '2027-02-15', bis: '2027-02-19' })],
        vergangene: [abwesenheit({ id: 5, von: '2026-08-03', bis: '2026-08-21' })],
    });
    await page.goto(SEITE);
    const schalter = inhalt(page).getByRole('switch', { name: 'Automatisch antworten' }).first();
    await expect(schalter).toBeChecked();
    await designPruefung(page, info, 'abwesenheit-statuskarte');

    const klicks = await klickZaehler(page);
    await schalter.click();
    await expect(page.getByText('Automatische Antwort ausgeschaltet.')).toBeVisible();
    expect(await klicks()).toBe(1);
    await expect(schalter).not.toBeChecked();
    await designPruefung(page, info, 'abwesenheit-ausgeschaltet');

    await page.getByRole('button', { name: 'Rückgängig' }).click();
    await expect(page.getByText('Automatische Antwort eingeschaltet.')).toBeVisible();
    await expect(schalter).toBeChecked();
    expect(stub.geschrieben.map((g) => g.body!.aktiv)).toEqual([false, true]);

    await knopf(page, 'Frühere Abwesenheiten (1)').click();
    await inhalt(page).getByRole('button', { name: 'Text übernehmen: 03.08.2026 bis 21.08.2026' }).click();
    await expect(inhalt(page).getByRole('textbox', { name: 'Nachricht' })).toContainText('vielen Dank für Ihre Nachricht');
});

test('Vorschlag der Glocke führt in drei Klicks zur gespeicherten Abwesenheit', async ({ page }, info) => {
    const stub = await stubbeAbwesenheit(page, { glocke: true });
    await page.goto(SEITE);
    await expect(inhalt(page).getByText('Keine Abwesenheit eingestellt')).toBeVisible();

    const klicks = await klickZaehler(page);
    await page.getByRole('button', { name: /Benachrichtigungen/ }).click();
    const oeffnen = page.getByRole('dialog', { name: 'Benachrichtigungen' }).getByRole('link', { name: /Dein Urlaub ist genehmigt/ });
    await expect(oeffnen).toBeVisible();
    await designPruefung(page, info, 'abwesenheit-glocke', { primaerAktion: oeffnen });
    await oeffnen.click();
    await expect(inhalt(page).getByText('Aus deinem genehmigten Urlaub übernommen')).toBeVisible();
    await expect(knopf(page, 'Von')).toHaveText(/23\.12\.2026/);
    await expect(page).toHaveURL(/\?reiter=abwesenheit$/);
    await designPruefung(page, info, 'abwesenheit-aus-glocke', { primaerAktion: knopf(page, 'Speichern') });
    await knopf(page, 'Speichern').click();
    await expect(page.getByText('Abwesenheit gespeichert.')).toBeVisible();
    expect(await klicks()).toBe(3);
    expect(stub.geschrieben).toHaveLength(1);

    await page.getByRole('button', { name: /Benachrichtigungen/ }).click();
    await expect(page.getByRole('link', { name: '1 Antwort auf deine Anträge' })).toBeVisible();
    await expect(oeffnen).toHaveCount(0);
});

test('Seltenes unter „Mehr Einstellungen“, Fehler vom Server lässt alles stehen', async ({ page }, info) => {
    await stubbeAbwesenheit(page, { speicherFehler: 'In diesem Zeitraum gibt es schon eine Abwesenheit.' });
    await page.goto(`${SEITE}&von=2026-12-23&bis=2027-01-10`);
    const nachricht = inhalt(page).getByRole('textbox', { name: 'Nachricht' });
    await nachricht.press('ControlOrMeta+End');
    await nachricht.pressSequentially(' Wieder da ab ');
    await inhalt(page).getByRole('button', { name: /^Mehr Einstellungen/ }).click();
    await inhalt(page).getByRole('button', { name: 'Ende in die Nachricht einfügen' }).click();
    await expect(vorschau(page)).toContainText('Wieder da ab 10.01.2027');
    await inhalt(page).getByRole('switch', { name: 'Meine Signatur anhängen' }).click();
    await designPruefung(page, info, 'abwesenheit-mehr-einstellungen', { primaerAktion: knopf(page, 'Speichern') });

    await knopf(page, 'Speichern').click();
    await expect(inhalt(page).getByRole('alert')).toHaveText('In diesem Zeitraum gibt es schon eine Abwesenheit.');
    await expect(nachricht).toContainText('Wieder da ab Ende');
    await inhalt(page).getByRole('tab', { name: 'Signaturen' }).click();
    await inhalt(page).getByRole('tab', { name: 'Abwesenheit' }).click();
    await expect(nachricht).toContainText('Wieder da ab Ende');
});

test('Nur mit der Tastatur: neue Abwesenheit anlegen und speichern', async ({ page }) => {
    const stub = await stubbeAbwesenheit(page);
    await page.goto(SEITE);
    await knopf(page, 'Neue Abwesenheit').focus();
    await page.keyboard.press('Enter');
    await expect(knopf(page, 'Von')).toBeFocused();
    for (const [feld, datum] of [['Von', '23.12.2026'], ['Bis', '10.01.2027']] as const) {
        await knopf(page, feld).focus();
        await page.keyboard.press('Enter');
        const eingabe = page.getByRole('dialog', { name: `${feld} auswählen` }).getByLabel('Datum eingeben');
        await eingabe.fill(datum);
        await eingabe.press('Enter');
    }
    await knopf(page, 'Speichern').focus();
    await page.keyboard.press('Enter');
    await expect.poll(() => stub.geschrieben.length).toBe(1);
});

test('Admin: alle Benutzer ansehen und Firmenurlaub für alle Postfächer einstellen', async ({ page }, info) => {
    const stub = await stubbeAbwesenheit(page, {
        admin: true, eintraege: [abwesenheit()],
        betrieb: [{ ...abwesenheit({ id: 50, von: '2026-08-03', bis: '2026-08-21' }), titel: 'Betriebsferien Sommer', allePostfaecher: true, postfaecher: [] }],
    });
    await page.goto(SEITE);
    await inhalt(page).getByRole('radio', { name: 'Alle Benutzer' }).click();
    await expect(inhalt(page).getByText('Antwortet gerade, bis 06.12.2026')).toBeVisible();
    await designPruefung(page, info, 'abwesenheit-alle-benutzer');
    await inhalt(page).getByRole('button', { name: /Erika Musterfrau.*Abwesenheit öffnen/ }).click();
    await expect(inhalt(page).getByRole('heading', { name: 'Abwesenheit von Erika Musterfrau' })).toBeVisible();
    await designPruefung(page, info, 'abwesenheit-benutzer');

    await inhalt(page).getByRole('radio', { name: 'Firmenurlaub' }).click();
    await knopf(page, 'Neuer Firmenurlaub').click();
    await datumTippen(page, 'Von', '23.12.2026');
    await datumTippen(page, 'Bis', '06.01.2027');
    await inhalt(page).getByRole('radio', { name: 'Nur bestimmte' }).click();
    await designPruefung(page, info, 'firmenurlaub-formular');
    await inhalt(page).getByRole('radio', { name: 'Alle Postfächer' }).click();
    await inhalt(page).getByRole('button', { name: /^Mehr Einstellungen/ }).click();
    await inhalt(page).getByLabel('Name (sieht nur ihr)').fill('Weihnachten');
    await expect(vorschau(page)).not.toContainText('Weihnachten');
    await knopf(page, 'Speichern').click();
    await expect(page.getByText('Firmenurlaub gespeichert.')).toBeVisible();
    expect(stub.geschrieben).toEqual([{ weg: 'POST /betrieb', body: expect.objectContaining({ titel: 'Weihnachten', allePostfaecher: true, postfachIds: [] }) }]);
    await expect(inhalt(page).getByText('Alle Postfächer antworten')).toBeVisible();
    await designPruefung(page, info, 'firmenurlaub-liste');
});

test('Ohne Postfach: Hinweis statt Knopf', async ({ page }, info) => {
    await stubbeAbwesenheit(page, { postfachHinweis: 'KEIN_POSTFACH' });
    await page.goto(SEITE);
    await expect(inhalt(page).getByText('Dir ist noch kein Postfach zugeordnet. Das macht ein Admin in der Benutzerverwaltung.')).toBeVisible();
    await expect(knopf(page, 'Neue Abwesenheit')).toHaveCount(0);
    await designPruefung(page, info, 'abwesenheit-kein-postfach');
});
