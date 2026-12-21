import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { json, stubbeEmailCenter } from './hilfen/postfaecher';

/**
 * „KI-Optimierung“ im E-Mail-Formular fragt vor dem Formulieren nach dem Stil.
 * „Ton des Verlaufs übernehmen“ gibt es nur beim Antworten (zitierte Mail im Editor).
 * Nur Dummy-Daten (DSGVO).
 */

type KiAnfrage = { body: string; context: string | null; stil?: string };

async function stubbeKi(page: Page, antwort: { status: number; body: unknown }) {
    const anfragen: KiAnfrage[] = [];
    // Nach stubbeEmailCenter registriert – gewinnt also für diesen Pfad.
    await page.route('**/api/email/beautify', route => {
        anfragen.push(route.request().postDataJSON() as KiAnfrage);
        return json(route, antwort.body, antwort.status);
    });
    return anfragen;
}

/** Schreibt eigenen Text vor Signatur und Zitat, wie es der Nutzer tun würde. */
async function eigenenTextVoranstellen(page: Page, text: string) {
    const editor = page.getByRole('textbox', { name: 'Nachricht' });
    await editor.evaluate((el, t) => {
        const absatz = document.createElement('p');
        absatz.textContent = t;
        el.prepend(absatz);
        el.dispatchEvent(new Event('input', { bubbles: true }));
    }, text);
    return editor;
}

test('Antworten: Stil „Ton des Verlaufs übernehmen“ per Tastatur wählen, Vorschlag ersetzt nur den eigenen Text', async ({ page }, info) => {
    await stubbeEmailCenter(page);
    const anfragen = await stubbeKi(page, { status: 200, body: { body: '<p>Gern machen wir Ihnen ein Angebot.</p>' } });
    await page.goto('/emails/inbox/701');
    await page.getByRole('button', { name: 'Antworten', exact: true }).first().click();
    const editor = page.getByRole('textbox', { name: 'Nachricht' });
    await expect(editor).toContainText('Können Sie uns ein Angebot machen?');
    await eigenenTextVoranstellen(page, 'ja machen wir');

    const knopf = page.getByRole('button', { name: 'KI-Optimierung' });
    await knopf.click();
    const menue = page.getByRole('menu');
    await expect(menue.getByRole('menuitem')).toHaveText([
        /Nur Rechtschreibung.*Fehler korrigieren, Stil bleibt/,
        /Förmlicher/,
        /Lockerer/,
        /Ton des Verlaufs übernehmen.*Anrede und Ton wie in der letzten Mail/,
    ]);
    await designPruefung(page, info, 'email-ki-stil-menue-antwort');

    // Menü per Tastatur: ans Ende springen (Verlauf) und mit Enter wählen
    await page.keyboard.press('End');
    await expect(menue.getByRole('menuitem', { name: /Ton des Verlaufs/ })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(menue).toHaveCount(0);

    await expect(editor).toContainText('Gern machen wir Ihnen ein Angebot.');
    await expect(editor).not.toContainText('ja machen wir');
    await expect(editor).toContainText('Können Sie uns ein Angebot machen?');
    expect(anfragen).toHaveLength(1);
    expect(anfragen[0]).toMatchObject({ body: '<p>ja machen wir</p>', stil: 'VERLAUF' });
    expect(anfragen[0].context).toContain('Können Sie uns ein Angebot machen?');
});

test('Neue Mail: ohne Verlauf nur drei Stile, Info-Knopf erklärt, Ablehnung erscheint als Meldung', async ({ page }, info) => {
    await stubbeEmailCenter(page);
    const anfragen = await stubbeKi(page, { status: 400, body: { message: 'Unbekannter Schreibstil.' } });
    await page.goto('/emails/inbox');
    await page.getByRole('button', { name: 'Neue E-Mail' }).click();
    await eigenenTextVoranstellen(page, 'hallo, termin passt');

    await page.getByRole('button', { name: 'Mehr zu: Text mit KI überarbeiten' }).click();
    await expect(page.getByText(/Dein Text geht samt Formatierung an die KI/)).toBeVisible();
    await designPruefung(page, info, 'email-ki-stil-info');
    await page.keyboard.press('Escape');
    await expect(page.getByText(/Dein Text geht samt Formatierung an die KI/)).toHaveCount(0);

    await page.getByRole('button', { name: 'KI-Optimierung' }).click();
    const menue = page.getByRole('menu');
    await expect(menue.getByRole('menuitem')).toHaveCount(3);
    await expect(menue.getByRole('menuitem', { name: /Ton des Verlaufs/ })).toHaveCount(0);
    await designPruefung(page, info, 'email-ki-stil-menue-neu');
    await menue.getByRole('menuitem', { name: /Lockerer/ }).click();

    await expect(page.getByText('Unbekannter Schreibstil.')).toBeVisible();
    await expect(page.getByRole('textbox', { name: 'Nachricht' })).toContainText('hallo, termin passt');
    expect(anfragen).toEqual([{ body: '<p>hallo, termin passt</p>', context: null, stil: 'LOCKER' }]);
});

test('Antworten mit Generator-Signatur: KI-Stil hängt die Signatur genau einmal an und schickt sie nicht an die KI', async ({ page }) => {
    await stubbeEmailCenter(page);
    // Signatur aus einem Signatur-Generator: „email-signature“ steckt nur in der Bild-Adresse.
    await page.route('**/api/email/signatures/default**', route => json(route, {
        html: '<table><tbody><tr><td>'
            + '<img src="https://cdn.example.com/tools/email-signature-generator/icons/phone.png" alt="Telefon"> 0123 456789'
            + '</td></tr><tr><td>Max Mustermann</td></tr></tbody></table>',
    }));
    const anfragen = await stubbeKi(page, { status: 200, body: { body: '<p>Sehr geehrte Damen und Herren, gern erstellen wir ein Angebot.</p>' } });
    await page.goto('/emails/inbox/701');
    await page.getByRole('button', { name: 'Antworten', exact: true }).first().click();
    const editor = page.getByRole('textbox', { name: 'Nachricht' });
    await expect(editor.locator('.email-signature')).toHaveCount(1);
    await eigenenTextVoranstellen(page, 'ja machen wir');

    await page.getByRole('button', { name: 'KI-Optimierung' }).click();
    await page.getByRole('menu').getByRole('menuitem', { name: /Förmlicher/ }).click();

    await expect(editor).toContainText('gern erstellen wir ein Angebot.');
    await expect(editor.locator('.email-signature')).toHaveCount(1);
    await expect(editor.locator('img[alt="Telefon"]')).toHaveCount(1);
    await expect(editor).toContainText('Können Sie uns ein Angebot machen?');
    expect(anfragen).toHaveLength(1);
    expect(anfragen[0]).toMatchObject({ body: '<p>ja machen wir</p>', stil: 'FOERMLICH' });
    expect(anfragen[0].body).not.toContain('Max Mustermann');
    expect(anfragen[0].body).not.toContain('email-signature-generator');
});
