import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';

/**
 * E-Mail-Center: Jede Zeile der Mail-Liste zeigt rechts oben das volle Datum mit Jahr
 * und darunter die Uhrzeit, in jedem Ordner (hier Posteingang und Entwürfe), auch bei
 * heutigen Mails. Stern und Löschknopf bleiben daneben, lange Absender werden gekürzt.
 * /api gestubbt, nur Dummy-Daten.
 */
const heute = new Date();
heute.setHours(14, 32, 0, 0);
const heuteIso = new Date(heute.getTime() - heute.getTimezoneOffset() * 60_000).toISOString().slice(0, 19);
const heuteDatum = heute.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });

const basis = { type: 'EMAIL', direction: 'IN', recipient: 'info@musterbetrieb.example', attachments: [], zuordnungTyp: 'KEINE', isRead: true, folder: 'inbox' };
const POSTEINGANG = [
    { ...basis, id: 1, subject: 'Anfrage Carport', sentAt: heuteIso, fromAddress: 'Max Mustermann <max.mustermann@example.com>', body: 'Bitte um ein Angebot.' },
    {
        ...basis, id: 2, subject: 'Lieferschein 4711', sentAt: '2025-01-03T08:05:00', isRead: false,
        fromAddress: 'Metallbau und Stahlhandel Mustermann & Söhne Großhandelsgesellschaft <vertrieb@example.com>', body: 'Anbei der Lieferschein.',
    },
];
const ENTWURF = { id: 7, recipient: 'erika.musterfrau@example.com', subject: 'Angebot Geländer', body: '<p>Hallo</p>', updatedAt: '2026-12-13T09:41:00' };

const json = (route: Route, body: unknown) => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });

async function vorbereiten(page: Page) {
    await page.route('**/api/**', route => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/emails/stats') return json(route, { inboxCount: 1, inboxTotal: POSTEINGANG.length, trashTotal: 0 });
        if (pfad === '/api/emails/drafts/count') return json(route, { count: 1 });
        if (pfad === '/api/emails/drafts') return json(route, [ENTWURF]);
        if (pfad.endsWith('/absender-postfaecher')) return json(route, [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }]);
        if (pfad === '/api/emails/inbox') return json(route, POSTEINGANG);
        return json(route, []);
    });
}

const zeile = (page: Page, text: string) => page.getByTestId('email-listenzeile').filter({ hasText: text });

test('Mail-Liste zeigt immer Datum mit Jahr und darunter die Uhrzeit', async ({ page }, info) => {
    await vorbereiten(page);
    await page.goto('/emails/inbox');

    // Auch eine heutige Mail zeigt das Datum, nicht nur die Uhrzeit.
    const heutige = zeile(page, 'Anfrage Carport');
    await expect(heutige.locator('time')).toHaveText(`${heuteDatum}14:32`);
    const alte = zeile(page, 'Lieferschein 4711');
    const zeit = alte.locator('time');
    await expect(zeit.getByText('03.01.2025')).toBeVisible();
    await expect(zeit.getByText('08:05')).toBeVisible();

    // Uhrzeit steht unter dem Datum, rechtsbündig; der Stern daneben bleibt oben.
    const datumBox = (await zeit.getByText('03.01.2025').boundingBox())!;
    const uhrBox = (await zeit.getByText('08:05').boundingBox())!;
    expect(uhrBox.y).toBeGreaterThan(datumBox.y + datumBox.height - 1);
    expect(Math.abs((uhrBox.x + uhrBox.width) - (datumBox.x + datumBox.width))).toBeLessThan(1);
    const sternBox = (await alte.getByRole('button', { name: 'Markieren' }).boundingBox())!;
    expect(sternBox.y).toBeLessThan(uhrBox.y);
    expect(sternBox.x + sternBox.width).toBeLessThanOrEqual(datumBox.x);

    // Der lange Absender wird gekürzt, bleibt aber links vom Zeitpunkt.
    const absender = alte.getByText(/^Metallbau und Stahlhandel/);
    const absenderBox = (await absender.boundingBox())!;
    expect(absenderBox.x + absenderBox.width).toBeLessThanOrEqual(sternBox.x);
    // Absender, Betreff und Vorschau kürzt die Liste gewollt (truncate); deshalb ohne
    // die strenge Kürzungsprüfung. Dass der Zeitpunkt vollständig bleibt, prüfen die Zeilen oben.
    await designPruefung(page, info, 'email-liste-datum-posteingang', { strengePruefungen: false });

    await page.goto('/emails/drafts');
    const entwurf = page.getByText('Angebot Geländer').locator('xpath=ancestor::div[contains(@class,"border-l-amber-400")]');
    await expect(entwurf.locator('time')).toHaveText('13.12.202609:41');
    await designPruefung(page, info, 'email-liste-datum-entwuerfe', { strengePruefungen: false });
});
