import { belegBild } from './hilfen/belegBild';
import { designPruefung } from './hilfen/design';
import { beleg, bewegung, stubbeKasse, type KasseStub } from './hilfen/kasse';
import { inhalt } from './hilfen/seite';
import { expect, test } from './hilfen/test';

/** Seite „Kasse“: Kennzahlen, Hinweise, Kassenbuch, Buchung im Seitenfenster, alte Adresse. Nur Dummy-Daten. */

const HEUTE = new Date('2026-12-10T10:00:00');
const LANG = 'Musterbaustoffe'.repeat(12);
const mitBuchungen = (): Partial<KasseStub> => ({
    bestand: 412.3,
    bewegungen: [
        bewegung({ belegId: 1, datum: '2026-12-02', beschreibung: 'Kunde Mustermann zahlt bar', lieferantName: 'Max Mustermann', kategorie: 'KASSE_EINNAHME', betrag: 200, saldoNachher: 480 }),
        bewegung({ belegId: 2, datum: '2026-12-04', beschreibung: 'Schrauben und Dübel', sachkontoBezeichnung: 'Werkzeug und Kleinteile', betrag: -47.7, saldoNachher: 432.3 }),
        bewegung({ belegId: 3, datum: '2026-12-08', beschreibung: 'Porto', lieferantName: 'Post Beispiel', betrag: -20, saldoNachher: 412.3 }),
    ],
    belege: [
        beleg({ id: 2, status: 'VALIDIERT', beschreibung: 'Schrauben und Dübel', betragBrutto: 47.7, sachkontoBezeichnung: 'Werkzeug und Kleinteile', sachkontoNummer: '4980', festgeschrieben: true, laufendeNummer: 91, belegDatum: '2026-12-04' }),
        beleg({ id: 7 }), beleg({ id: 8, betragBrutto: 64.5 }),
    ],
});

test('Kennzahlen, Hinweise und Kassenbuch; Suche und Monat stehen in der Adresse', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    await stubbeKasse(page, { ...mitBuchungen(), gehalt: { monat: '2026-12', name: 'Erika Mustermann', betrag: 603, faelligAm: '2026-12-10', zahlweg: 'BAR', fehlbetrag: 190.7, hindernis: null, weitereOffen: 0 } });
    await page.goto('/kasse');
    await expect(inhalt(page).getByText('2 Bar-Bons warten auf Prüfung')).toBeVisible();
    await expect(inhalt(page).getByText('Ehegattengehalt ist heute fällig')).toBeVisible();
    const zeilen = inhalt(page).getByRole('table', { name: 'Kassenbuch' }).locator('tbody tr');
    await expect(zeilen).toHaveCount(3);
    await expect(zeilen.first()).toContainText('Porto');
    await designPruefung(page, info, 'kasse-seite', { primaerAktion: page.getByRole('button', { name: 'Geld ausgegeben' }) });
    await designPruefung(page, info, 'kasse-seite-ganz', { ganzeSeite: true });
    await page.getByRole('searchbox', { name: 'Kassenbuch durchsuchen' }).fill('post');
    await expect(zeilen).toHaveCount(1);
    await expect(page).toHaveURL(/suche=post/);
    await page.getByRole('searchbox', { name: 'Kassenbuch durchsuchen' }).fill('');
    await expect(zeilen).toHaveCount(3);
    await expect(page).not.toHaveURL(/suche=/);
    await page.getByRole('button', { name: 'Voriger Monat' }).click();
    await expect(page).toHaveURL(/monat=2026-11/);
    await expect(inhalt(page).getByText('Im November 2026 gibt es noch keine Buchung.')).toBeVisible();
    await page.goBack();
    await expect(zeilen).toHaveCount(3);
});

test('Buchung ansehen und mit Grund stornieren, Bestand und Zeile ändern sich', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    const s = await stubbeKasse(page, mitBuchungen());
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Schrauben und Dübel' }).click();
    const panel = page.getByRole('dialog');
    await expect(panel.getByText('Fest gebucht')).toBeVisible();
    await designPruefung(page, info, 'kasse-buchung-ansehen');
    await panel.getByRole('button', { name: 'Stornieren' }).click();
    const frage = page.getByRole('dialog', { name: /storn/i });
    await frage.getByRole('textbox').fill('Doppelt eingetragen');
    await designPruefung(page, info, 'kasse-storno');
    await frage.getByRole('button', { name: /storn/i }).click();
    await expect(page.getByText(/Buchung storniert\. In der Kasse sind jetzt 460,00\s€\./)).toBeVisible();
    await expect(inhalt(page).getByText('Storniert', { exact: true })).toBeVisible();
    await expect(inhalt(page).getByText('Gegenbuchung', { exact: true })).toBeVisible();
    expect(s.gespeichert[0]).toEqual({ pfad: '/api/buchhaltung/kassenbuch/belege/2/storno', body: { grund: 'Doppelt eingetragen' } });
});

test('Datei im Seitenfenster an eine fest gebuchte Buchung hängen und ansehen', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    const s = await stubbeKasse(page, mitBuchungen());
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Schrauben und Dübel' }).click();
    const panel = page.getByRole('dialog');
    await panel.getByLabel('Foto oder PDF anhängen').setInputFiles({ name: 'quittung.png', mimeType: 'image/png', buffer: belegBild() });
    await expect(page.getByText('Datei an die Buchung gehängt.')).toBeVisible();
    const datei = panel.getByRole('button', { name: /quittung-unterschrieben\.png/ });
    await expect(datei).toBeVisible();
    await datei.scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'kasse-buchung-datei-angehaengt');
    await datei.click();
    await expect(page.getByRole('dialog', { name: 'quittung-unterschrieben.png' })).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(panel).toBeVisible();
    expect(s.gespeichert.map((g) => g.pfad)).toEqual(['/api/buchhaltung/belege/2/anhaenge']);
});

test('Unter dem Mindestbestand steht eine Warnung, lange Wörter laufen nicht über', async ({ page }, info) => {
    await page.clock.setFixedTime(HEUTE);
    await stubbeKasse(page, { bestand: 20, mindestbestand: 50, bewegungen: [bewegung({ belegId: 1, beschreibung: LANG, lieferantName: LANG })] });
    await page.goto('/kasse');
    await expect(inhalt(page).getByText(/Unter dem Mindestbestand von 50,00\s€/)).toBeVisible();
    await designPruefung(page, info, 'kasse-mindestbestand');
    expect(await inhalt(page).evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(true);
});

test('Anleitung und „Was steht wo?“ sind erreichbar', async ({ page }, info) => {
    await stubbeKasse(page);
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Weitere', exact: true }).click();
    await designPruefung(page, info, 'kasse-weitere');
    await page.getByRole('menuitem', { name: 'So funktioniert die Kasse' }).click();
    const anleitung = page.getByRole('dialog', { name: 'So funktioniert die Kasse' });
    await expect(anleitung.getByRole('heading', { name: 'Ehegattengehalt' })).toBeAttached();
    await designPruefung(page, info, 'kasse-anleitung');
    await page.keyboard.press('Escape');
    await expect(anleitung).toHaveCount(0);
    await page.getByRole('button', { name: /Was steht wo\?/ }).click();
    await expect(page.getByText('Rechnung, bar bezahlt')).toBeVisible();
    await designPruefung(page, info, 'kasse-was-steht-wo', { strengePruefungen: false });
});

test('Alte Adresse führt weiter, ein Bar-Beleg landet auf der Kasse', async ({ page }) => {
    await stubbeKasse(page, mitBuchungen());
    await page.goto('/belege-kasse');
    await expect(page).toHaveURL(/\/belege$/);
    await page.goto('/belege-kasse?belegId=2');
    await expect(page).toHaveURL(/\/kasse\?.*belegId=2/);
    await expect(page.getByRole('dialog')).toContainText('Fest gebucht');
});
