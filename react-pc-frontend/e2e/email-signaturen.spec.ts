import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';
import { stubbeSignaturen } from './hilfen/signaturen';

/**
 * E-Mail-Signaturen: Admin legt den Firmenstandard fest (Aufbau, eigenes HTML, KI),
 * sieht die Mitarbeiter und die automatischen E-Mails; Mitarbeiter ändern nur ihre
 * Angaben. Backend gestubbt, nur Dummy-Daten (DSGVO).
 */

const speichern = (page: Page) => inhalt(page).getByRole('button', { name: 'Speichern', exact: true });
const vorschau = (page: Page) => inhalt(page).frameLocator('iframe[title="Vorschau der Signatur"]');
/** Aufnahme erst, wenn die Vorschau zu den Eingaben passt. */
const vorschauFertig = (page: Page) => expect(inhalt(page).getByRole('status', { name: 'Vorschau wird geladen' })).toHaveCount(0);
const bereich = (page: Page, name: string) => inhalt(page).getByRole('radiogroup', { name: 'Bereich' }).getByRole('radio', { name });

async function testFoto(page: Page): Promise<Buffer> {
    const base64 = await page.evaluate(() => {
        const canvas = document.createElement('canvas');
        canvas.width = 800;
        canvas.height = 800;
        const ctx = canvas.getContext('2d')!;
        ctx.fillStyle = '#94a3b8';
        ctx.fillRect(0, 0, 800, 800);
        return canvas.toDataURL('image/png').split(',')[1];
    });
    return Buffer.from(base64, 'base64');
}

test('Admin führt den Firmenstandard ein und gestaltet ihn mit der KI', async ({ page }, info) => {
    const stub = await stubbeSignaturen(page, { admin: true, ohneStandard: true });
    await page.goto('/email-einstellungen');

    await expect(inhalt(page).getByText('Noch kein Firmenstandard')).toBeVisible();
    await expect(vorschau(page).getByText('Max Mustermann')).toBeVisible();
    await designPruefung(page, info, 'signatur-firmenstandard-neu', { primaerAktion: speichern(page) });

    await inhalt(page).getByRole('button', { name: 'Logo nach rechts' }).click();
    await inhalt(page).getByRole('button', { name: 'Entwurf ändern' }).click();
    await expect(inhalt(page).getByText('Das Logo steht jetzt rechts neben den Kontaktdaten.')).toBeVisible();
    await expect(vorschau(page).locator('td + td').getByAltText('Logo')).toBeVisible();
    await expect(inhalt(page).getByText('Das Logo steht jetzt rechts neben den Kontaktdaten.')).toBeInViewport();
    await designPruefung(page, info, 'signatur-ki', { primaerAktion: speichern(page) });
    expect(stub.gesendet.map((g) => g.weg)).toEqual(['POST /ki']);

    await inhalt(page).getByRole('button', { name: 'Rückgängig: Logo nach rechts' }).click();
    await expect(inhalt(page).getByRole('radio', { name: /Klassisch mit Foto/ })).toBeChecked();
    await inhalt(page).getByRole('radio', { name: /Modern mit Farbbalken/ }).click();
    await speichern(page).click();
    const dialog = page.getByRole('dialog', { name: 'Firmenstandard für alle einführen?' });
    await designPruefung(page, info, 'signatur-firmenstandard-rueckfrage');
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(page.getByText('Firmenstandard gespeichert. 12 Signaturen neu erstellt.')).toBeVisible();
    await expect(inhalt(page).getByText('Gespeichert am 26.12.2026 von Erika Admin')).toBeVisible();
    expect(stub.gesendet.at(-1)).toMatchObject({ weg: 'PUT /firmenstandard', body: { version: null, daten: { vorlage: 'modern-balken' } } });
});

test('Admin gibt der KI einen Screenshot als Vorbild mit', async ({ page }, info) => {
    const stub = await stubbeSignaturen(page, { admin: true });
    await page.goto('/email-einstellungen');
    await expect(vorschau(page).getByText('Max Mustermann')).toBeVisible();

    // Bildschirmfoto einer erfundenen Signatur, einmal per Knopf und einmal aus der Zwischenablage.
    const base64 = await page.evaluate(() => {
        const canvas = document.createElement('canvas');
        canvas.width = 1400;
        canvas.height = 600;
        const ctx = canvas.getContext('2d')!;
        ctx.fillStyle = '#fff';
        ctx.fillRect(0, 0, 1400, 600);
        ctx.fillStyle = '#1e3a8a';
        ctx.fillRect(60, 80, 30, 440);
        ctx.font = 'bold 90px Arial';
        ctx.fillText('Erika Musterfrau', 140, 190);
        ctx.fillStyle = '#334155';
        ctx.font = '56px Arial';
        ['Beispiel Holzbau GmbH', 'Tel. 0999 000000', 'erika@example.com'].forEach((zeile, i) => ctx.fillText(zeile, 140, 300 + i * 90));
        return canvas.toDataURL('image/png').split(',')[1];
    });
    await expect(inhalt(page).getByRole('button', { name: 'Bild hinzufügen' })).toBeEnabled();
    await inhalt(page).getByLabel('Musterbild auswählen').setInputFiles({ name: 'vorbild-signatur.png', mimeType: 'image/png', buffer: Buffer.from(base64, 'base64') });
    await expect(inhalt(page).getByRole('img', { name: 'Musterbild vorbild-signatur.png' })).toBeVisible();
    await expect(inhalt(page).getByLabel('Wie soll die Signatur aussehen?')).toHaveValue('Gestalte die Signatur so wie auf dem Bild.');
    await inhalt(page).getByLabel('Wie soll die Signatur aussehen?').evaluate((feld, daten) => {
        const bytes = Uint8Array.from(atob(daten), (z) => z.charCodeAt(0));
        const zwischenablage = new DataTransfer();
        zwischenablage.items.add(new File([bytes], 'image.png', { type: 'image/png' }));
        feld.dispatchEvent(new ClipboardEvent('paste', { clipboardData: zwischenablage, bubbles: true, cancelable: true }));
    }, base64);
    await expect(inhalt(page).getByRole('list', { name: 'Musterbilder' }).getByRole('img')).toHaveCount(2);
    await inhalt(page).getByRole('button', { name: 'Entwurf ändern' }).scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'signatur-ki-musterbilder', { primaerAktion: speichern(page) });

    await inhalt(page).getByRole('button', { name: 'Entwurf ändern' }).click();
    await expect(inhalt(page).getByText('Das Logo steht jetzt rechts neben den Kontaktdaten.')).toBeVisible();
    const bilder = stub.gesendet.at(-1)?.body.bilder as { name: string; dataUri: string }[];
    expect(bilder.map((b) => b.name)).toEqual(['vorbild-signatur.png', 'image.png']);
    expect(bilder[0].dataUri).toMatch(/^data:image\/png;base64,/);
    await expect(inhalt(page).getByRole('list', { name: 'Musterbilder' }).getByRole('img')).toHaveCount(2);
});

test('KI für Signaturen ausgeschaltet: ruhiger Hinweis mit Weg zu den Einstellungen', async ({ page }, info) => {
    await stubbeSignaturen(page, { admin: true, kiAus: true });
    await page.goto('/email-einstellungen');
    const link = inhalt(page).getByRole('link', { name: 'Zu den KI-Funktionen' });
    await expect(link).toHaveAttribute('href', '/einstellungen#ki/funktionen');
    await link.scrollIntoViewIfNeeded();
    await expect(inhalt(page).getByRole('button', { name: 'Entwurf ändern' })).toHaveCount(0);
    await designPruefung(page, info, 'signatur-ki-aus');
});

test('Admin lädt eigenes HTML hoch, ergänzt den Namen und speichert', async ({ page }, info) => {
    const stub = await stubbeSignaturen(page, { admin: true });
    await page.goto('/email-einstellungen');

    await inhalt(page).getByRole('radio', { name: /Eigenes HTML/ }).click();
    await expect(inhalt(page).getByText(/Es fehlt noch das HTML/)).toBeVisible();
    await inhalt(page).getByLabel('HTML-Datei auswählen').setInputFiles({ name: 'signatur.html', mimeType: 'text/html', buffer: Buffer.from('<p><b>{{FIRMA}}</b><br>Tel. {{TELEFON}}</p><script>alert(1)</script>') });
    const hinweise = inhalt(page).getByRole('status', { name: 'Hinweise zum HTML' });
    await expect(hinweise.getByText('Skripte wurden entfernt.')).toBeVisible();
    await vorschauFertig(page);
    await hinweise.scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'signatur-eigenes-html', { primaerAktion: speichern(page) });

    await inhalt(page).getByRole('button', { name: /{{NAME}} einfügen/ }).click();
    await expect(hinweise.getByText(/{{NAME}} fehlt/)).toHaveCount(0);
    await expect(vorschau(page).getByText('Max Mustermann')).toBeVisible();
    await speichern(page).click();
    await expect(page.getByText(/Firmenstandard gespeichert/)).toBeVisible();
    expect(stub.gesendet.at(-1)).toMatchObject({ body: { version: 1, daten: { vorlage: 'eigenes-html' } } });
});

test('Admin sieht, was bei Mitarbeitern fehlt, und richtet automatische E-Mails ein', async ({ page }, info) => {
    const stub = await stubbeSignaturen(page, { admin: true, ohneAutomatische: true });
    await page.goto('/email-einstellungen');

    await bereich(page, 'Mitarbeiter').click();
    await expect(inhalt(page).getByText('Kein Mitarbeiter zugewiesen')).toBeVisible();
    await expect(inhalt(page).getByText('4 von 31 angezeigt')).toBeVisible();
    await designPruefung(page, info, 'signatur-mitarbeiter');
    await inhalt(page).getByRole('button', { name: /^Max Mustermann/ }).click();
    await inhalt(page).getByLabel('Position').fill('Metallbaumeister');

    // Ungespeichertes: erst nach „Verwerfen“ geht es weiter.
    await bereich(page, 'Automatische E-Mails').click();
    await page.getByRole('dialog', { name: 'Änderungen verwerfen?' }).getByRole('button', { name: 'Verwerfen' }).click();
    await expect(inhalt(page).getByText(/^Noch nicht eingerichtet\. /)).toBeVisible();
    await inhalt(page).getByRole('button', { name: 'Firmenstandard übernehmen' }).click();
    await inhalt(page).getByLabel('Absenderzeile').fill('Ihr Team von Mustermann Metallbau');
    await expect(vorschau(page).getByText('Ihr Team von Mustermann Metallbau')).toBeVisible();
    await inhalt(page).getByRole('heading', { name: 'Automatische E-Mails' }).scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'signatur-automatische-mails', { primaerAktion: speichern(page) });
    await speichern(page).click();
    await expect(page.getByText('Signatur für automatische E-Mails gespeichert.')).toBeVisible();
    expect(stub.gesendet.map((g) => g.weg)).toEqual(['PUT /automatische-mails']);
});

test('Mitarbeiter ergänzt Position und Foto in „Meine Signatur“', async ({ page }, info) => {
    const stub = await stubbeSignaturen(page);
    await page.goto('/email-einstellungen');

    await expect(inhalt(page).getByRole('radiogroup', { name: 'Bereich' })).toHaveCount(0);
    await inhalt(page).getByLabel('Position').fill('Metallbaumeister');
    await inhalt(page).getByLabel('Telefon', { exact: true }).fill('0931 123456-12');
    await page.getByTestId('bild-datei-foto').setInputFiles({ name: 'foto.png', mimeType: 'image/png', buffer: await testFoto(page) });
    await expect(vorschau(page).locator('img[src^="data:image/jpeg"]')).toBeVisible();
    await expect(vorschau(page).getByText('Tel. 0931 123456-12')).toBeVisible();
    await designPruefung(page, info, 'signatur-meine', { primaerAktion: speichern(page) });

    await inhalt(page).getByRole('button', { name: 'Telefon: automatischen Wert nehmen' }).click();
    await expect(inhalt(page).getByLabel('Telefon', { exact: true })).toHaveValue('0931 123456');
    await speichern(page).click();
    await expect(page.getByText('Signatur gespeichert.')).toBeVisible();
    expect(stub.gesendet).toHaveLength(1);
    expect(stub.gesendet[0].body).toMatchObject({ position: 'Metallbaumeister', telefon: null, mobil: null });
});
