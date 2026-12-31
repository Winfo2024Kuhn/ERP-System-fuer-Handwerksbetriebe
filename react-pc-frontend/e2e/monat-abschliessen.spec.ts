import { designPruefung } from './hilfen/design';
import { beleg, bewegung, stubbeKasse } from './hilfen/kasse';
import { inhalt } from './hilfen/seite';
import { expect, test } from './hilfen/test';
import { tippflaechenGrossGenug } from './hilfen/tippflaechen';

/** Monat abschließen: Offenes klären (mit Sprung zu den Bons und zurück), Kasse zählen, abschließen, fertig. */

test('November abschließen, vom offenen Bar-Bon bis zum Fertig-Zustand', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    const s = await stubbeKasse(page, { bestand: 320, letzteZaehlung: { am: '2026-11-15', differenz: 0 }, belege: [beleg({ id: 5, belegDatum: '2026-11-20', beschreibung: 'Schrauben', sachkontoId: 2 })] });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'November abschließen' }).click();
    let dialog = page.getByRole('dialog', { name: 'November 2026 abschließen' });
    await expect(dialog.getByText('1 Bar-Bon ist nicht geprüft')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'Weiter zum Zählen' })).toBeDisabled();
    await expect(dialog.getByText('Prüf zuerst die Bar-Bons.')).toBeVisible();
    await designPruefung(page, info, 'abschluss-1-klaeren');

    await dialog.getByRole('button', { name: 'Bons prüfen' }).click();
    const pruefen = page.getByRole('dialog', { name: 'Bar-Bons prüfen' });
    await pruefen.getByRole('button', { name: 'In die Kasse eintragen' }).click();
    await expect(pruefen.getByRole('heading', { name: 'Alle Bar-Bons sind geprüft' })).toBeVisible();
    await designPruefung(page, info, 'abschluss-bons-fertig');
    await pruefen.getByRole('button', { name: 'Weiter mit dem Abschluss' }).click();

    dialog = page.getByRole('dialog', { name: 'November 2026 abschließen' });
    await expect(dialog.getByText('Alle Bar-Bons sind geprüft')).toBeVisible();
    await dialog.getByRole('button', { name: 'Weiter zum Zählen' }).click();
    await expect(dialog.getByText(/Laut Kassenbuch sind 300,00\s€ in der Kasse/)).toBeVisible();
    await dialog.getByRole('button', { name: /^100.*mehr/ }).click();
    await expect(dialog.getByText(/Es fehlen 200,00\s€/)).toBeVisible();
    await dialog.getByRole('button', { name: /^200.*mehr/ }).click();
    await expect(dialog.getByText('keiner')).toBeVisible();
    await designPruefung(page, info, 'abschluss-2-zaehlen', { primaerAktion: dialog.getByRole('button', { name: 'Zählung speichern' }) });
    await dialog.getByRole('button', { name: 'Zählung speichern' }).click();

    await expect(dialog.getByText('Das lässt sich nicht zurücknehmen.')).toBeVisible();
    const abschliessen = dialog.getByRole('button', { name: 'November abschließen' });
    await designPruefung(page, info, 'abschluss-3-abschliessen', { primaerAktion: abschliessen });
    await abschliessen.click();
    await expect(dialog.getByText('Die Kasse ist für November abgeschlossen.')).toBeVisible();
    await designPruefung(page, info, 'abschluss-fertig', { primaerAktion: dialog.getByRole('button', { name: 'Zu den Belegen' }) });
    await dialog.getByRole('button', { name: 'Schließen', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    await expect(inhalt(page).getByText(/Abgeschlossen bis November 2026/)).toBeVisible();
    await expect(page.getByRole('button', { name: 'Dezember abschließen' })).toBeDisabled();
    expect(s.gespeichert.map((g) => g.pfad.replace('/api/buchhaltung/', ''))).toEqual(['belege/5', 'kassenbuch/zaehlungen', 'kassenbuch/abschluss']);
    expect(s.gespeichert[2].body).toEqual({ jahr: 2026, monat: 11, bemerkung: null });
});

test('Handy: Schritt 1 zeigt, was fehlt, auch wenn es nicht bar ist', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    // Erst so hoch, dass die ganze Seite ueber der festen Fussleiste steht, danach in echter Handy-Groesse.
    await page.setViewportSize({ width: 390, height: 1700 });
    await stubbeKasse(page, { bewegungen: [bewegung({ belegId: 1 })], belege: [beleg({ id: 5 }), beleg({ id: 6, zahlungsart: 'EC-Karte', belegKategorie: 'BANK', platz: 'KASSENBONS', seite: 'BELEGE' })],
        gehalt: { monat: '2026-12', name: 'Erika Mustermann', betrag: 603, faelligAm: '2026-12-10', zahlweg: 'BAR', fehlbetrag: 0, hindernis: null, weitereOffen: 0 } });
    await page.goto('/kasse');
    await expect(inhalt(page).getByRole('table', { name: 'Kassenbuch' })).toBeVisible();
    await designPruefung(page, info, 'kasse-handy', { primaerAktion: page.getByRole('button', { name: 'Geld ausgegeben' }) });
    await tippflaechenGrossGenug(inhalt(page));
    await page.setViewportSize({ width: 390, height: 844 });
    await page.getByRole('button', { name: 'November abschließen' }).click();
    const dialog = page.getByRole('dialog', { name: 'November 2026 abschließen' });
    await expect(dialog.getByRole('button', { name: 'Belege prüfen' })).toBeVisible();
    await expect(dialog.getByText('Das Gehalt hält den Abschluss nicht auf.')).toBeVisible();
    await designPruefung(page, info, 'abschluss-handy');
    await tippflaechenGrossGenug(dialog);
    // Schmale Handys und breitere Schriften: Der Knopf bleibt unter dem Text und liegt nicht auf dem InfoButton.
    await page.setViewportSize({ width: 360, height: 844 });
    await tippflaechenGrossGenug(dialog);
});

test('Belege ohne Datum: aus dem Abschluss der Reihe nach nachtragen und zurück', async ({ page }, info) => {
    await page.clock.setFixedTime(new Date('2026-12-10T10:00:00'));
    // Geprüft und bar, ungeprüft und mit Karte: beides hält jeden Monat auf.
    const s = await stubbeKasse(page, { belege: [
        beleg({ id: 5, belegDatum: null, status: 'VALIDIERT', beschreibung: 'Schrauben', sachkontoId: 2 }),
        beleg({ id: 6, belegDatum: null, zahlungsart: 'EC-Karte', belegKategorie: 'BANK', platz: 'KASSENBONS', seite: 'BELEGE', gegenpartei: 'Tankstelle Beispiel' }),
    ] });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'November abschließen' }).click();
    const dialog = page.getByRole('dialog', { name: 'November 2026 abschließen' });
    await expect(dialog.getByText('2 Belege haben kein Datum')).toBeVisible();
    await expect(dialog.getByText('Trag zuerst das fehlende Datum ein.')).toBeVisible();
    await expect(dialog.getByText('Alle Bar-Bons sind geprüft')).toHaveCount(0);
    await designPruefung(page, info, 'abschluss-ohne-datum');

    await dialog.getByRole('button', { name: 'Datum eintragen' }).click();
    const fenster = page.getByRole('dialog', { name: 'Belege ohne Datum' });
    await expect(fenster.getByText('0 von 2 erledigt')).toBeVisible();
    await expect(fenster.getByText(/Ohne Datum gehört ein Beleg in keinen Monat/)).toBeVisible();
    await expect(page).toHaveURL(/abschluss=1.*pruefen=ohnedatum/);
    const weiter = fenster.getByRole('button', { name: 'Speichern & nächster Beleg' });
    await expect(weiter).toBeDisabled();
    await designPruefung(page, info, 'ohne-datum-beleg', { primaerAktion: weiter });

    const trageEin = async () => {
        await fenster.getByRole('button', { name: 'Datum auf dem Beleg' }).click();
        await page.getByRole('button', { name: 'Heute', exact: true }).click();
    };
    await trageEin();
    await weiter.click();
    await expect(fenster.getByText('1 von 2 erledigt')).toBeVisible();
    await expect(fenster.getByText('Tankstelle Beispiel')).toBeVisible();

    // Neu laden mitten im Stapel: Der offene Beleg ist wieder da, der erledigte nicht.
    await page.reload();
    await expect(fenster.getByText('0 von 1 erledigt')).toBeVisible();
    await page.setViewportSize({ width: 390, height: 844 });
    await designPruefung(page, info, 'ohne-datum-handy');
    await tippflaechenGrossGenug(fenster);
    await trageEin();
    await fenster.getByRole('button', { name: 'Speichern', exact: true }).click();

    await expect(fenster.getByRole('heading', { name: 'Alle Belege ohne Datum sind erledigt' })).toBeVisible();
    await designPruefung(page, info, 'ohne-datum-fertig');
    await fenster.getByRole('button', { name: 'Weiter mit dem Abschluss' }).click();
    await expect(dialog.getByText('Alle Bar-Bons sind geprüft')).toBeVisible();
    await expect(dialog.getByRole('button', { name: 'Weiter zum Zählen' })).toBeEnabled();
    expect(s.gespeichert.map((g) => [g.pfad, g.body.belegDatum])).toEqual([['/api/buchhaltung/belege/5', '2026-12-10'], ['/api/buchhaltung/belege/6', '2026-12-10']]);
});
