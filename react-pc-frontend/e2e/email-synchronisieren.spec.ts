import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';

/**
 * E-Mail-Center: „Synchronisieren“ fragt die Mail-Server sofort ab. Der Knopf zeigt, dass es läuft,
 * danach steht die neue Mail ohne Neuladen in der Liste. /api gestubbt, nur Dummy-Daten.
 */
const basis = { type: 'EMAIL', direction: 'IN', recipient: 'info@musterbetrieb.example', attachments: [], zuordnungTyp: 'KEINE', isRead: true, folder: 'inbox' };
const ALT = { ...basis, id: 1, subject: 'Anfrage Carport', sentAt: '2026-12-13T09:41:00', fromAddress: 'Max Mustermann <max.mustermann@example.com>', body: 'Bitte um ein Angebot.' };
const NEU = { ...basis, id: 2, subject: 'Fotos vom Geländer', sentAt: '2026-12-13T10:02:00', isRead: false, fromAddress: 'Erika Musterfrau <erika.musterfrau@example.com>', body: 'Wie besprochen.' };
const TEILFEHLER = '1 von 2 Postfächern ließ sich nicht synchronisieren.';

const json = (route: Route, body: unknown) => route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(body) });

/** Die Synchronisierung hängt, bis der Test sie freigibt; erst danach liefert der Posteingang die neue Mail. */
async function vorbereiten(page: Page, antwort: { status: string; meldung: string }) {
    let freigeben!: () => void;
    const freigabe = new Promise<void>(resolve => { freigeben = resolve; });
    let fertig = false;
    await page.route('**/api/**', async route => {
        const pfad = new URL(route.request().url()).pathname;
        if (pfad === '/api/emails/abrufen') {
            expect(route.request().method()).toBe('POST');
            await freigabe;
            fertig = true;
            return json(route, antwort);
        }
        if (pfad === '/api/emails/stats') return json(route, { inboxCount: fertig ? 1 : 0, inboxTotal: fertig ? 2 : 1 });
        if (pfad === '/api/emails/drafts/count') return json(route, { count: 0 });
        if (pfad.endsWith('/absender-postfaecher')) return json(route, [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }]);
        if (pfad === '/api/emails/inbox') return json(route, fertig ? [NEU, ALT] : [ALT]);
        return json(route, []);
    });
    return { freigeben };
}

const zeile = (page: Page, text: string) => page.getByTestId('email-listenzeile').filter({ hasText: text });

test('Synchronisieren zeigt den Ladezustand und danach die neue Mail', async ({ page }, info) => {
    const { freigeben } = await vorbereiten(page, { status: 'FERTIG', meldung: 'Alles geholt.' });
    await page.goto('/emails/inbox');
    await expect(zeile(page, ALT.subject)).toBeVisible();
    const knopf = page.getByRole('button', { name: 'Synchronisieren', exact: true });
    // Absender, Betreff und Vorschau kürzt die Liste gewollt (truncate), deshalb ohne die Kürzungsprüfung.
    await designPruefung(page, info, 'email-sync-ruhe', { primaerAktion: knopf, strengePruefungen: false });
    const ruhe = (await knopf.boundingBox())!;

    await knopf.click();
    const laeuft = page.getByRole('button', { name: 'Wird synchronisiert …' });
    await expect(laeuft).toBeDisabled();
    // Der Wechsel der Beschriftung verschiebt nichts.
    expect(await laeuft.boundingBox()).toEqual(ruhe);
    await designPruefung(page, info, 'email-sync-laeuft', { strengePruefungen: false });

    freigeben();
    await expect(zeile(page, NEU.subject)).toBeVisible();
    await expect(knopf).toBeEnabled();
    await expect(page.getByRole('region', { name: 'Meldungen' }).getByText('Alles geholt.')).toBeVisible();
    await designPruefung(page, info, 'email-sync-fertig', { primaerAktion: knopf, strengePruefungen: false });

    await page.getByRole('button', { name: 'Mehr zu: Synchronisierung' }).click();
    const erklaerung = page.getByRole('dialog', { name: 'Synchronisierung' });
    await expect(erklaerung).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'email-sync-info', { strengePruefungen: false });
});

test('Geht ein Postfach nicht, steht die Meldung da und die Mails der übrigen kommen trotzdem', async ({ page }, info) => {
    const { freigeben } = await vorbereiten(page, { status: 'FEHLER', meldung: TEILFEHLER });
    await page.goto('/emails/inbox');
    await page.getByRole('button', { name: 'Synchronisieren', exact: true }).click();
    freigeben();
    await expect(page.getByRole('alert').filter({ hasText: TEILFEHLER })).toBeVisible();
    await expect(zeile(page, NEU.subject)).toBeVisible();
    await designPruefung(page, info, 'email-sync-fehler', { strengePruefungen: false });
});
