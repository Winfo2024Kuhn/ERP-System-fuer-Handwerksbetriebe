import type { Page } from '@playwright/test';
import { designPruefung } from './hilfen/design';
import { beleg, stubbeKasse } from './hilfen/kasse';
import { inhalt } from './hilfen/seite';
import { expect, test } from './hilfen/test';
import { tippflaechenGrossGenug } from './hilfen/tippflaechen';

/** Belege der Reihe nach prüfen: vom ersten Klick bis „Alle Belege sind geprüft“. Nur Dummy-Daten. */

const HANDY = { width: 390, height: 844 };
const rechnung = beleg({ id: 1, dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'Überweisung', zahlungsstatus: 'OFFEN', belegNummer: 'RE-4711', lieferantId: 8, lieferantName: 'Stahlhandel Beispiel GmbH', gegenpartei: null, betragBrutto: 357, betragNetto: 300, platz: 'RECHNUNGEN_UND_OFFENE_POSTEN', seite: 'BELEGE' });
const tanken = beleg({ id: 2, belegKategorie: 'BANK', zahlungsart: 'EC-Karte', gegenpartei: 'Tankstelle Beispiel', beschreibung: 'Diesel', betragBrutto: 71.4, betragNetto: 60, platz: 'KASSENBONS', seite: 'BELEGE' });
const quittung = beleg({ id: 3, belegKategorie: 'BANK', zahlungsart: 'EC-Karte', gegenpartei: 'Baumarkt Beispiel', beschreibung: 'Schrauben', betragBrutto: 23.8, betragNetto: 20, platz: 'KASSENBONS', seite: 'BELEGE' });

const fenster = (page: Page, name = 'Belege prüfen') => page.getByRole('dialog', { name, exact: true });

test('Der Reihe nach prüfen: Rechnung, Kassenbon und ein doch bar bezahlter Bon bis zum Ende', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    const s = await stubbeKasse(page, { belege: [rechnung, tanken, quittung].map((b) => ({ ...b })) });
    await page.goto('/belege');
    await expect(inhalt(page).getByRole('heading', { name: '3 Belege warten auf die Prüfung' })).toBeVisible();
    await expect(inhalt(page).getByText('Danach in: Rechnungen und Offene Posten')).toBeVisible();
    const start = page.getByRole('button', { name: 'Der Reihe nach prüfen' });
    await designPruefung(page, info, 'belege-noch-zu-pruefen', { primaerAktion: start });
    await start.click();

    const dialog = fenster(page);
    await expect(dialog.getByText('0 von 3 erledigt')).toBeVisible();
    await expect(dialog.getByText('Stahlhandel Beispiel GmbH').first()).toBeVisible();
    await expect(dialog.getByTestId('folge')).toHaveText('Steht danach in Rechnungen und Offene Posten.');
    await designPruefung(page, info, 'belege-stapel-rechnung', { primaerAktion: dialog.getByRole('button', { name: 'Speichern & nächster Beleg' }) });
    // Noch nichts am Beleg getan: Enter führt erst zum Knopf, das zweite Mal speichert.
    await expect(dialog.getByText('Beleg angesehen? Enter führt zum Knopf, noch einmal Enter speichert.')).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(dialog.getByRole('button', { name: 'Speichern & nächster Beleg' })).toBeFocused();
    await page.keyboard.press('Enter');

    await expect(dialog.getByText('1 von 3 erledigt')).toBeVisible();
    await expect(page.getByText('Beleg gespeichert. Steht jetzt in Rechnungen und Offene Posten.')).toBeVisible();
    await expect(dialog.getByTestId('folge')).toHaveText('Steht danach in Belege, Kassenbons. In die Kasse kommt nichts.');
    await dialog.getByRole('button', { name: 'Speichern & nächster Beleg' }).click();

    await expect(dialog.getByText('2 von 3 erledigt')).toBeVisible();
    await dialog.getByRole('button', { name: 'Zahlweg wechseln' }).click();
    await dialog.getByRole('radio', { name: 'Bar', exact: true }).click();
    await expect(dialog.getByTestId('folge')).toHaveText('Bar bezahlt: Wähl noch aus, wofür das war.');
    await expect(dialog.getByRole('button', { name: 'In die Kasse eintragen' })).toBeDisabled();
    await dialog.getByRole('button', { name: 'Wofür war das?' }).click();
    await page.getByRole('option', { name: /Werkzeug und Kleinteile/ }).click();
    await expect(dialog.getByTestId('folge')).toContainText(/Steht danach in Kasse\. Bargeld danach: 276,20\s€/);
    await designPruefung(page, info, 'belege-stapel-doch-bar', { primaerAktion: dialog.getByRole('button', { name: 'In die Kasse eintragen' }) });
    await dialog.getByRole('button', { name: 'In die Kasse eintragen' }).click();

    await expect(dialog.getByRole('heading', { name: 'Alle Belege sind geprüft' })).toBeVisible();
    await expect(page.getByRole('button', { name: 'In der Kasse ansehen' })).toBeVisible();
    await designPruefung(page, info, 'belege-stapel-fertig', { primaerAktion: dialog.getByRole('button', { name: 'Schließen', exact: true }) });
    await dialog.getByRole('button', { name: 'Schließen', exact: true }).click();
    await expect(inhalt(page).getByRole('heading', { name: 'Alles geprüft' })).toBeVisible();
    expect(s.gespeichert.map((g) => g.pfad)).toEqual([1, 2, 3].map((id) => `/api/buchhaltung/belege/${id}`));
    expect(s.gespeichert[0].body).toMatchObject({ status: 'VALIDIERT', lieferantId: 8 });
    // „Noch nicht“ stand nur vorn, gewählt hat es niemand.
    expect(s.gespeichert[0].body).not.toHaveProperty('zahlungsstatus');
    expect(s.gespeichert[2].body).toMatchObject({ zahlungsart: 'Bar', sachkontoId: 2, belegKategorie: 'KASSE_AUSGABE' });
    expect(s.bestand).toBe(276.2);
});

test('Schnelles Enter und Doppelklick speichern nie den nächsten, noch ungesehenen Beleg', async ({ page }) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    const s = await stubbeKasse(page, { belege: [tanken, { ...quittung, mimeType: 'application/pdf', originalDateiname: 'quittung.pdf' }, { ...tanken, id: 4, gegenpartei: 'Waschpark Beispiel' }].map((b) => ({ ...b })) });
    await page.goto('/belege?pruefen=belege');
    const dialog = fenster(page);
    await expect(dialog.getByText(/^Beleg angesehen\?/)).toBeVisible();
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    await page.keyboard.press('Enter');
    await expect(dialog.getByText('1 von 3 erledigt')).toBeVisible();
    await expect(dialog.getByText('Schrauben').first()).toBeVisible();
    await expect(dialog.locator('canvas')).toBeVisible();
    // Sobald man am Beleg etwas getan hat, reicht ein Enter.
    expect(s.gespeichert).toHaveLength(1);
    await page.keyboard.press('ArrowDown');
    await expect(dialog.getByText('Enter speichert.', { exact: true })).toBeVisible();
    await dialog.getByRole('button', { name: 'Speichern & nächster Beleg' }).dblclick();
    await expect(dialog.getByText('2 von 3 erledigt')).toBeVisible();
    await expect(dialog.getByText('Waschpark Beispiel').first()).toBeVisible();
    await expect(dialog.getByText(/^(Beleg angesehen\?|Enter speichert)/)).toBeVisible();
    expect(s.gespeichert).toHaveLength(2);
});

test('Vorauskasse: bezahlt steht vorn, das PDF ist da und geht groß auf', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    const s = await stubbeKasse(page, { belege: [{ ...rechnung, zahlungsart: 'Rechnung', mimeType: 'application/pdf', originalDateiname: 'rechnung.pdf', zahlstandVorschlag: { bezahlt: true, grund: 'VORAUSKASSE' } }] });
    await page.goto('/belege?pruefen=belege');
    const dialog = fenster(page);
    await expect(dialog.getByText('Vom Bankkonto bezahlt am 10.12.2026')).toBeVisible();
    await expect(dialog.getByText('Bei diesem Lieferanten zahlst du im Voraus.')).toBeVisible();
    await expect(dialog.getByTestId('folge')).toHaveText('Steht danach in Rechnungen. In die Kasse kommt nichts.');
    await expect(dialog.locator('canvas')).toBeVisible();
    await designPruefung(page, info, 'belege-vorauskasse', { primaerAktion: dialog.getByRole('button', { name: 'Speichern', exact: true }) });
    await dialog.getByRole('button', { name: 'rechnung.pdf groß ansehen' }).click();
    await expect(page.getByRole('dialog', { name: 'rechnung.pdf' }).locator('canvas')).toBeVisible();
    await designPruefung(page, info, 'belege-vorauskasse-pdf-gross');
    await page.keyboard.press('Escape');
    await expect(page.getByRole('dialog', { name: 'rechnung.pdf' })).toHaveCount(0);
    await expect(dialog).toBeVisible();

    // Handy: Das PDF lädt verborgen und muss trotzdem da sein, sobald man es ansieht.
    await page.setViewportSize(HANDY);
    await page.reload();
    await dialog.getByRole('button', { name: 'Beleg ansehen' }).click();
    await expect(dialog.locator('canvas')).toBeVisible();
    await designPruefung(page, info, 'belege-vorauskasse-handy-pdf');
    await dialog.getByRole('button', { name: 'Zurück zu den Angaben' }).click();
    // Hohe Tippflächen: Der Text sitzt trotzdem in der Mitte.
    await dialog.getByRole('button', { name: 'Zahlweg wechseln' }).click();
    const versatz = await dialog.getByRole('radio', { name: 'Bank' }).evaluate((knopf) => {
        const mitte = (el: Element) => { const { top, height } = el.getBoundingClientRect(); return top + height / 2; };
        return Math.abs(mitte(knopf) - mitte(knopf.firstElementChild!));
    });
    expect(versatz).toBeLessThan(2);
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(dialog.getByRole('heading', { name: 'Alle Belege sind geprüft' })).toBeVisible();
    expect(s.gespeichert[0].body).toMatchObject({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-12-10', zahlungsart: 'Überweisung' });
});

test('Abgeschlossener Monat: Die Absage bleibt am Fenster stehen, die Eingaben bleiben', async ({ page }, info) => {
    await stubbeKasse(page, {
        belege: [beleg({ id: 5, belegDatum: '2026-10-28', sachkontoId: 2, beschreibung: 'Schrauben' })],
        sonst: (route, pfad) => pfad === '/api/buchhaltung/belege/5' && route.request().method() === 'PUT'
            ? route.fulfill({ status: 409, json: { message: 'Der Monat dieses Datums ist bereits abgeschlossen.', hinweis: 'Nimm als Datum einen Tag im laufenden Monat und schreib dir das echte Datum dazu. Abgeschlossene Monate bleiben unverändert.' } }) : undefined,
    });
    await page.goto('/kasse?pruefen=bar');
    const dialog = fenster(page, 'Bar-Bons prüfen');
    await dialog.getByRole('button', { name: 'In die Kasse eintragen' }).click();
    await expect(dialog.getByRole('alert')).toContainText('bereits abgeschlossen');
    await designPruefung(page, info, 'bar-bon-monat-zu');
    // Datum und Notiz klappen gleich auf, dort liegt der Ausweg.
    await dialog.getByRole('textbox', { name: 'Notiz' }).fill('Bon vom 28.10.');
    await expect(dialog.getByRole('alert')).toHaveCount(0);
});

test('Bar-Bon ist doch mit Karte bezahlt: verlässt die Kasse und wartet unter Belege', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    const s = await stubbeKasse(page, { belege: [beleg({ id: 5, beschreibung: 'Schrauben' })] });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Bons prüfen' }).click();
    const dialog = fenster(page, 'Bar-Bons prüfen');
    await dialog.getByRole('button', { name: 'Zahlweg wechseln' }).click();
    await dialog.getByRole('radio', { name: 'EC-Karte' }).click();
    await expect(dialog.getByTestId('folge')).toHaveText('Kommt nicht in die Kasse. Wartet danach unter Belege, Noch zu prüfen.');
    await designPruefung(page, info, 'bar-bon-doch-karte');
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await page.getByRole('button', { name: 'Beleg öffnen' }).click();
    await expect(page).toHaveURL(/\/belege\?.*belegId=5/);
    await expect(fenster(page)).toBeVisible();
    expect(s.bestand).toBe(300);
});

test('Überspringen und Aufhören verlieren nichts ohne Rückfrage', async ({ page }) => {
    const s = await stubbeKasse(page, { belege: [{ ...tanken }, { ...quittung }] });
    await page.goto('/belege');
    await page.getByRole('button', { name: /Tankstelle Beispiel/ }).click();
    const dialog = fenster(page);
    await dialog.getByRole('button', { name: 'Angaben bearbeiten' }).click();
    await dialog.getByRole('textbox', { name: 'Notiz' }).fill('Transporter');
    await dialog.getByRole('button', { name: 'Überspringen' }).click();
    await page.getByRole('button', { name: 'Weiter bearbeiten' }).click();
    await expect(dialog.getByRole('textbox', { name: 'Notiz' })).toHaveValue('Transporter');
    await page.keyboard.press('Escape');
    await page.getByRole('button', { name: 'Verwerfen', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    await expect(inhalt(page).getByRole('heading', { name: '2 Belege warten auf die Prüfung' })).toBeVisible();
    expect(s.gespeichert).toEqual([]);
});

test('Rechnung ohne Lieferant: der ähnliche lässt sich zuordnen', async ({ page }, info) => {
    const s = await stubbeKasse(page, {
        belege: [{ ...rechnung, lieferantId: null, lieferantName: null, kiVorgeschlagenerLieferant: 'Stahlhandel Beispiel' }],
        sonst: (route, pfad) => pfad === '/api/lieferanten' ? route.fulfill({ json: { lieferanten: [{ id: 8, lieferantenname: 'Stahlhandel Beispiel GmbH', ort: 'Musterstadt' }], gesamt: 1, seite: 0, seitenGroesse: 20 } }) : undefined,
    });
    await page.goto('/belege');
    await page.getByRole('button', { name: /Lieferant fehlt/ }).click();
    const dialog = fenster(page);
    await expect(dialog.getByTestId('folge')).toHaveText('Klär zuerst, von wem die Rechnung ist.');
    await expect(dialog.getByRole('button', { name: 'Speichern', exact: true })).toBeDisabled();
    await expect(dialog.getByText('Stahlhandel Beispiel GmbH')).toBeVisible();
    await designPruefung(page, info, 'belege-lieferant-fehlt');
    await dialog.getByRole('button', { name: 'Zuordnen', exact: true }).click();
    await dialog.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(dialog.getByRole('heading', { name: 'Alle Belege sind geprüft' })).toBeVisible();
    expect(s.gespeichert[0].body).toMatchObject({ lieferantId: 8 });
});

test('Handy: Belege-Seite und Prüffenster', async ({ page }, info) => {
    // Erst so hoch, dass die ganze Seite ueber der festen Fussleiste steht, danach in echter Handy-Groesse.
    await page.setViewportSize({ ...HANDY, height: 1300 });
    await stubbeKasse(page, { belege: [{ ...rechnung }, { ...tanken }] });
    await page.goto('/belege');
    const start = page.getByRole('button', { name: 'Der Reihe nach prüfen' });
    await expect(inhalt(page).getByText('Tankstelle Beispiel')).toBeVisible();
    await designPruefung(page, info, 'belege-handy', { primaerAktion: start });
    await tippflaechenGrossGenug(inhalt(page));
    await page.setViewportSize(HANDY);
    await start.click();
    const dialog = fenster(page);
    const speichern = dialog.getByRole('button', { name: 'Speichern & nächster Beleg' });
    await designPruefung(page, info, 'belege-stapel-handy', { primaerAktion: speichern });
    await tippflaechenGrossGenug(dialog);
    await dialog.getByRole('button', { name: 'Beleg ansehen' }).click();
    await expect(dialog.getByRole('button', { name: /groß ansehen/ })).toBeVisible();
    await designPruefung(page, info, 'belege-stapel-handy-bild');
});

test('Ungültige und geleerte Angaben: Grund am Feld, nichts wird gespeichert', async ({ page }, info) => {
    const s = await stubbeKasse(page, { belege: [{ ...tanken }, { ...quittung }] });
    await page.goto('/belege?pruefen=belege&belegId=2');
    const dialog = fenster(page);
    await dialog.getByRole('button', { name: 'Angaben bearbeiten' }).click();
    await dialog.getByRole('textbox', { name: 'Netto' }).fill('60,123');
    await dialog.getByRole('textbox', { name: 'Betrag' }).fill('');
    await expect(dialog.getByText('Der Betrag lässt sich ersetzen, aber nicht entfernen.')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'Zwischenspeichern' })).toBeDisabled();
    await expect(dialog.getByRole('button', { name: 'Speichern & nächster Beleg' })).toBeDisabled();
    await designPruefung(page, info, 'belege-angaben-fehler');
    await dialog.getByRole('textbox', { name: 'Betrag' }).fill('71,40');
    await dialog.getByRole('textbox', { name: 'Netto' }).fill('60');
    await dialog.getByRole('button', { name: 'Zwischenspeichern' }).click();
    await expect(page.getByText('Beleg zwischengespeichert. Er wartet weiter auf die Prüfung.')).toBeVisible();
    expect(s.gespeichert).toHaveLength(1);
    expect(s.gespeichert[0].body).not.toHaveProperty('status');
});
