import type { Page } from '@playwright/test';
import { belegBild } from './hilfen/belegBild';
import { designPruefung } from './hilfen/design';
import { stubbeKasse } from './hilfen/kasse';
import { inhalt } from './hilfen/seite';
import { expect, test } from './hilfen/test';
import { tippflaechenGrossGenug } from './hilfen/tippflaechen';

/** Kassen-Einstellungen und das Ehegattengehalt: erinnern, bestätigen, Quittung anhängen. Nur Dummy-Daten. */

const HEUTE = new Date('2026-12-10T10:00:00');
const GEHALT = { monat: '2026-12', name: 'Erika Mustermann', betrag: 603, faelligAm: '2026-12-10', zahlweg: 'BAR', fehlbetrag: 0, hindernis: null, weitereOffen: 0 };

async function oeffneEinstellungen(page: Page) {
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Weitere' }).click();
    await page.getByRole('menuitem', { name: 'Kassen-Einstellungen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Kassen-Einstellungen' });
    await expect(dialog.getByRole('heading', { name: 'Bargeld' })).toBeVisible();
    return dialog;
}

test('Einstellungen: falsche Nummer sperrt das Speichern und sagt warum', async ({ page }, info) => {
    const s = await stubbeKasse(page);
    const dialog = await oeffneEinstellungen(page);
    const speichern = dialog.getByRole('button', { name: 'Speichern', exact: true });
    await designPruefung(page, info, 'kasse-einstellungen-dialog', { primaerAktion: speichern });
    await dialog.getByRole('textbox', { name: 'Beraternummer' }).fill('ABC');
    await expect(dialog.getByText('Nur Ziffern, höchstens 7 Stellen.')).toBeVisible();
    await expect(speichern).toBeDisabled();
    await dialog.getByRole('textbox', { name: 'Beraternummer' }).fill('1234567');
    await speichern.click();
    await expect(page.getByText('Kassen-Einstellungen gespeichert.')).toBeVisible();
    expect(s.gespeichert[0].body).toMatchObject({ datevBeraternummer: '1234567', wirtschaftsjahrBeginnMonat: 1 });
});

test('Einstellungen: Erinnerung ans Ehegattengehalt mit Person und Zahlweg', async ({ page }, info) => {
    const s = await stubbeKasse(page);
    const dialog = await oeffneEinstellungen(page);
    const speichern = dialog.getByRole('button', { name: 'Speichern', exact: true });
    await dialog.getByRole('switch', { name: 'Jeden Monat an das Gehalt erinnern' }).click();
    await expect(speichern).toBeDisabled();
    const person = dialog.getByRole('combobox', { name: 'Wer bekommt das Gehalt?' });
    await person.click();
    await page.getByRole('option', { name: 'Max Mustermann' }).click();
    await expect(dialog.getByRole('link', { name: 'Zu den Mitarbeitern' })).toBeVisible();
    await person.click();
    await page.getByRole('option', { name: 'Erika Mustermann' }).click();
    await expect(dialog.getByText(/603,00\s€\s*im Monat, laut Mitarbeiter/)).toBeVisible();
    await dialog.getByRole('radio', { name: /Überweisung/ }).click();
    await dialog.getByRole('textbox', { name: 'Tag des Monats (1–28)' }).fill('28');
    await designPruefung(page, info, 'kasse-einstellungen-ehegattengehalt', { primaerAktion: speichern });
    await speichern.click();
    await expect(dialog).toHaveCount(0);
    expect(s.gespeichert[0].body).toMatchObject({ ehegattengehaltAktiv: true, ehegattengehaltMitarbeiterId: 7, ehegattengehaltZahlweg: 'UEBERWEISUNG', ehegattengehaltTag: 28 });
    expect(s.gespeichert[0].body).not.toHaveProperty('ehegattengehaltBetrag');
});

test('Ehegattengehalt bar: fehlendes Geld klären, eintragen, unterschriebene Quittung anhängen', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    const s = await stubbeKasse(page, { bestand: 500, gehalt: { ...GEHALT, fehlbetrag: 103 } });
    await page.goto('/kasse');
    await inhalt(page).getByRole('button', { name: 'Geld übergeben' }).click();
    const dialog = page.getByRole('dialog', { name: 'Ehegattengehalt übergeben' });
    const fertig = dialog.getByRole('button', { name: 'Geld ist übergeben' });
    await expect(fertig).toBeDisabled();
    await expect(dialog.getByText('Sag zuerst, woher das fehlende Geld kam.')).toBeVisible();
    await designPruefung(page, info, 'gehalt-uebergeben', { primaerAktion: fertig });
    await dialog.getByRole('radio', { name: /Eigenes Geld eingelegt/ }).click();
    await fertig.click();
    await expect(page.getByText(/Gehalt an Erika Mustermann eingetragen\. In der Kasse sind jetzt 0,00\s€\./)).toBeVisible();

    const quittung = page.getByRole('dialog', { name: 'Lohnquittung' });
    await quittung.getByLabel('Foto der unterschriebenen Quittung anhängen').setInputFiles({ name: 'quittung.png', mimeType: 'image/png', buffer: Buffer.from(belegBild()) });
    await expect(quittung.getByRole('button', { name: /quittung-unterschrieben\.png/ })).toBeVisible();
    await designPruefung(page, info, 'gehalt-quittung');
    await quittung.getByRole('button', { name: 'Schließen', exact: true }).click();
    await expect(inhalt(page).getByText('Ehegattengehalt ist heute fällig')).toHaveCount(0);
    expect(s.gespeichert[0]).toEqual({ pfad: '/api/buchhaltung/kasse/ehegattengehalt/uebergabe', body: { monat: '2026-12', datum: '2026-12-10', fehlbetragQuelle: 'EIGENES_GELD' } });

    // Auch später erreichbar: Die Buchung im Kassenbuch zeigt alle Dateien.
    await page.getByRole('button', { name: 'Ehegattengehalt', exact: true }).click();
    await expect(page.getByRole('dialog').getByRole('button', { name: /quittung-unterschrieben\.png/ })).toBeVisible();
});

test('Ehegattengehalt ist bar eingestellt, diesen Monat aber überwiesen', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    const s = await stubbeKasse(page, { bestand: 500, gehalt: { ...GEHALT, fehlbetrag: 103 } });
    await page.goto('/kasse');
    await inhalt(page).getByRole('button', { name: 'Geld übergeben' }).click();
    await page.getByRole('dialog').getByRole('button', { name: 'Doch überwiesen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Ehegattengehalt überwiesen' });
    await expect(dialog.getByText('Gilt nur für Dezember 2026. Deine Einstellung bleibt, wie sie ist.')).toBeVisible();
    await expect(dialog.getByText(/In der Kasse fehlen/)).toHaveCount(0);
    await designPruefung(page, info, 'gehalt-doch-ueberwiesen', { primaerAktion: dialog.getByRole('button', { name: 'Als überwiesen eintragen' }) });
    await dialog.getByRole('button', { name: 'Als überwiesen eintragen' }).click();
    await page.getByRole('dialog', { name: 'Überweisung eintragen?' }).getByRole('button', { name: 'Überweisung eintragen' }).click();
    await expect(inhalt(page).getByText('Ehegattengehalt ist heute fällig')).toHaveCount(0);
    expect(s.gespeichert.map((g) => g.pfad)).toEqual(['/api/buchhaltung/kasse/ehegattengehalt/ueberweisung']);
    expect(s.bestand).toBe(500);
});

test('Ehegattengehalt per Überweisung ändert die Kasse nicht', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    const s = await stubbeKasse(page, { gehalt: { ...GEHALT, zahlweg: 'UEBERWEISUNG' } });
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto('/kasse');
    await inhalt(page).getByRole('button', { name: 'Überweisung eintragen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Ehegattengehalt überwiesen' });
    const fertig = dialog.getByRole('button', { name: 'Als überwiesen eintragen' });
    await expect(dialog.getByText('Danach in der Kasse')).toHaveCount(0);
    await designPruefung(page, info, 'gehalt-ueberwiesen-handy', { primaerAktion: fertig });
    await tippflaechenGrossGenug(dialog);
    await fertig.click();
    const frage = page.getByRole('dialog', { name: 'Überweisung eintragen?' });
    await expect(frage.getByText(/603,00\s€ an Erika Mustermann für Dezember 2026\. Das lässt sich nicht zurücknehmen\./)).toBeVisible();
    await designPruefung(page, info, 'gehalt-ueberwiesen-frage-handy');
    await frage.getByRole('button', { name: 'Überweisung eintragen' }).click();
    await expect(page.getByText('Überweisung an Erika Mustermann eingetragen. In der Kasse ändert sich nichts.')).toBeVisible();
    expect(s.gespeichert).toEqual([{ pfad: '/api/buchhaltung/kasse/ehegattengehalt/ueberweisung', body: { monat: '2026-12', datum: '2026-12-10' } }]);
    expect(s.bestand).toBe(300);
});
