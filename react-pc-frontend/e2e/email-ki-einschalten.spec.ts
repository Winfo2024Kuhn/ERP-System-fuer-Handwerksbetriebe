import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { mistralAnbieter, stubbeKiEinstellungen } from './hilfen/ki';
import { json, stubbeEmailCenter } from './hilfen/postfaecher';

/**
 * „Text verbessern“ und „Antwort schreiben“ sind ab Werk aus: Im Mailformular sind beide gesperrt und sagen, wo ein
 * Admin sie einschaltet. Schaltet er sie ein, sind sie sofort frei, ohne neue Anmeldung und ohne Neuladen.
 * Nur Dummy-Daten (DSGVO).
 */

const FUNKTIONEN = [
    { knopf: 'Text verbessern', name: 'E-Mail-Texte verbessern', frage: 'E-Mail-Texte von der KI verbessern lassen?', schluessel: 'EMAIL_TEXT' },
    { knopf: 'Antwort schreiben', name: 'E-Mail-Antworten vorschlagen', frage: 'E-Mail-Antworten von der KI vorschlagen lassen?', schluessel: 'EMAIL_ANTWORT' },
];

async function antworten(page: Page) {
    await page.getByRole('button', { name: 'Antworten', exact: true }).first().click();
    await expect(page.getByRole('textbox', { name: 'Nachricht' })).toContainText('Können Sie uns ein Angebot machen?');
}

test('Admin schaltet beide E-Mail-Funktionen in den Einstellungen ein, die Knöpfe sind danach sofort frei', async ({ page }, info) => {
    await stubbeEmailCenter(page);
    const ki = await stubbeKiEinstellungen(page, { anbieter: 'MISTRAL', anbieterListe: [mistralAnbieter(true)] });
    // Wie der Server: gemeldet wird, was nach dem Stand der Einstellungen wirklich läuft.
    await page.route('**/api/auth/me', route => json(route, {
        id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false,
        kiAktiv: true, kiFunktionen: ki.stand().funktionen.filter(f => f.status !== 'AUS').map(f => f.funktion),
    }));
    await page.goto('/emails/inbox/701');
    await antworten(page);
    for (const { knopf } of FUNKTIONEN) {
        const gesperrt = page.getByRole('button', { name: knopf, exact: true });
        await expect(gesperrt).toBeDisabled();
        await expect(gesperrt).toHaveAccessibleDescription(/noch nicht eingeschaltet.*Einstellungen → KI-Funktionen/);
    }
    await designPruefung(page, info, 'email-ki-einschalten-gesperrt');
    // Bleibt nur stehen, solange die Seite nicht neu geladen wird.
    await page.evaluate(() => { document.documentElement.dataset.ohneNeuladen = 'ja'; });

    await page.getByRole('button', { name: /^Vorlagen & Stammdaten/ }).click();
    await page.getByRole('link', { name: 'Einstellungen', exact: true }).click();
    await page.getByRole('tab', { name: /^KI-Funktionen/ }).click();
    await page.getByRole('navigation', { name: /KI/ }).getByRole('link', { name: /^Funktionen/ }).click();
    for (const { name, frage, schluessel } of FUNKTIONEN) {
        const zeile = page.getByRole('list', { name: 'KI-Funktionen' }).getByRole('listitem', { name });
        const schalter = zeile.getByRole('switch', { name: 'Einschalten' });
        await expect(schalter).toHaveAttribute('aria-checked', 'false');
        await schalter.click();
        const rueckfrage = page.getByRole('dialog', { name: frage });
        await expect(rueckfrage).toContainText('Mistral');
        await designPruefung(page, info, `email-ki-einschalten-rueckfrage-${schluessel.toLowerCase().replace('_', '-')}`);
        await rueckfrage.getByRole('button', { name: 'Einschalten' }).click();
        await expect(schalter).toHaveAttribute('aria-checked', 'true');
        expect(ki.aenderungen.at(-1)).toEqual({
            methode: 'PUT', pfad: `/api/settings/ki/funktionen/${schluessel}/zustimmung`, body: { zugestimmt: true },
        });
    }
    await page.getByRole('button', { name: 'Mehr zu: E-Mail-Texte verbessern' }).click();
    await expect(page.getByRole('dialog', { name: 'E-Mail-Texte verbessern' })).toContainText('Die Zustimmung gilt nur für Mistral.');
    await designPruefung(page, info, 'email-ki-einschalten-info');
    await page.keyboard.press('Escape');

    await page.getByRole('button', { name: /^Kommunikation/ }).click();
    await page.getByRole('link', { name: 'E-Mail Center', exact: true }).click();
    await page.getByText('Anfrage Balkongeländer').first().click();
    await antworten(page);
    for (const { knopf } of FUNKTIONEN) await expect(page.getByRole('button', { name: knopf, exact: true })).toBeEnabled();
    await page.getByRole('button', { name: 'Text verbessern', exact: true }).click();
    await expect(page.getByRole('menuitem', { name: /Nur Rechtschreibung/ })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('data-ohne-neuladen', 'ja');
});
