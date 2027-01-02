import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';

/**
 * E-Mail-Center: Löschen mit einem Klick (Knopf, Zeilenknopf, Entf) samt „Rückgängig“,
 * Papierkorb ohne endgültiges Löschen (nur „Wiederherstellen“), serverseitige Suche mit
 * Ordner-Schildern und Nachladen. /api komplett gestubbt, nur Dummy-Daten.
 */
const basis = { type: 'EMAIL', direction: 'IN', recipient: 'info@musterbetrieb.example', attachments: [], zuordnungTyp: 'KEINE', isRead: true };
const mail = (id: number, subject: string, folder = 'inbox', sentAt = '2026-10-12T09:00:00') => ({
    ...basis, id, subject, folder, sentAt,
    fromAddress: 'Max Mustermann <max.mustermann@example.com>',
    body: 'Bitte um ein Angebot.', htmlBody: '<p>Bitte um ein Angebot.</p>',
});

const POSTEINGANG = [
    mail(901, 'Anfrage Carport', 'inbox', '2026-10-12T09:00:00'),
    mail(902, 'Anfrage Zaun', 'inbox', '2026-10-12T08:30:00'),
    mail(903, 'Lieferschein 4711', 'inbox', '2026-10-11T14:00:00'),
];
const SPAM = [mail(960, 'Gewinnspiel Werkzeugkoffer', 'spam', '2026-10-12T07:00:00')];
const PAPIERKORB = [mail(950, 'Angebot Geländer', 'trash', '2026-10-10T09:00:00'), mail(951, 'Rechnung Zaun', 'trash', '2026-10-11T09:00:00')];

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

interface Mitschrift { papierkorb: number[][]; zurueck: number[][]; suche: URLSearchParams[]; geloescht: string[]; gesperrt: number[] }

/** Stubbt /api; der Papierkorb-Zustand lebt im Stub, damit „Rückgängig“ die Mail wirklich zurückbringt. */
async function vorbereiten(page: Page, suchTreffer?: (p: URLSearchParams) => unknown): Promise<Mitschrift> {
    const mit: Mitschrift = { papierkorb: [], zurueck: [], suche: [], geloescht: [], gesperrt: [] };
    const imPapierkorb = new Set<number>();
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        const ids = () => (anfrage.postDataJSON() as { ids: number[] }).ids;
        if (pfad === '/api/emails/papierkorb') { mit.papierkorb.push(ids()); ids().forEach(id => imPapierkorb.add(id)); return json(route, { verschoben: ids().length }); }
        if (pfad === '/api/emails/papierkorb/zurueckholen') { mit.zurueck.push(ids()); ids().forEach(id => imPapierkorb.delete(id)); return json(route, { zurueckgeholt: ids().length }); }
        // Endgültiges Löschen gibt es nicht mehr: jeder DELETE wird mitgeschrieben, damit der Test ihn bemerkt.
        if (anfrage.method() === 'DELETE') { mit.geloescht.push(pfad); return json(route, {}, 404); }
        if (pfad === '/api/emails/suche') { mit.suche.push(url.searchParams); return json(route, suchTreffer?.(url.searchParams) ?? { eintraege: [], hatMehr: false }); }
        if (pfad === '/api/emails/stats') return json(route, { inboxCount: 0, inboxTotal: POSTEINGANG.length - imPapierkorb.size, trashTotal: 1 });
        if (pfad === '/api/emails/drafts/count') return json(route, { count: 0 });
        if (pfad.endsWith('/absender-postfaecher')) return json(route, [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }]);
        if (pfad === '/api/emails/inbox') return json(route, POSTEINGANG.filter(m => !imPapierkorb.has(m.id)));
        const sperren = /\/api\/emails\/(\d+)\/block-sender$/.exec(pfad);
        if (sperren) { mit.gesperrt.push(Number(sperren[1])); return route.fulfill({ status: 200, body: 'Absender gesperrt' }); }
        if (pfad === '/api/emails/spam') return json(route, SPAM);
        if (pfad === '/api/emails/trash') return json(route, PAPIERKORB.filter(m => !mit.zurueck.flat().includes(m.id)));
        const alle = [...POSTEINGANG, ...PAPIERKORB, ...SPAM];
        const thread = /\/api\/emails\/(\d+)\/thread$/.exec(pfad);
        if (thread) { const m = alle.find(x => x.id === Number(thread[1])); return json(route, { rootEmailId: m?.id, focusedEmailId: m?.id, emails: [m] }); }
        const detail = /\/api\/emails\/(\d+)$/.exec(pfad);
        if (detail) return json(route, alle.find(x => x.id === Number(detail[1])) ?? {});
        return json(route, []);
    });
    return mit;
}

const AUSGEBLENDET = 'Ältere E-Mails sind nach 30 Tagen ausgeblendet. Gelöscht ist nichts, die Suche findet sie.';
const zeile = (page: Page, betreff: string) => page.getByTestId('email-listenzeile').filter({ hasText: betreff });

test('Löschen mit einem Klick: Papierkorb, Rückgängig und Entf-Taste', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/emails/inbox');
    await zeile(page, 'Anfrage Carport').click();
    const kopf = page.getByTestId('email-detail-header');
    await expect(kopf.getByRole('heading', { name: 'Anfrage Carport' })).toBeVisible();

    // Zeilenknopf erscheint beim Drüberfahren und per Tab direkt nach dem Stern – mit Fokus-Ring.
    const zeilenKnopf = zeile(page, 'Anfrage Zaun').getByRole('button', { name: 'In den Papierkorb (Entf)' });
    await expect(zeilenKnopf).toHaveCSS('opacity', '0');
    await zeile(page, 'Anfrage Zaun').hover();
    await expect(zeilenKnopf).toHaveCSS('opacity', '1');
    await page.mouse.move(900, 700);
    await zeile(page, 'Lieferschein 4711').getByRole('button', { name: 'Markieren' }).focus();
    await page.keyboard.press('Tab');
    const fokusKnopf = zeile(page, 'Lieferschein 4711').getByRole('button', { name: 'In den Papierkorb (Entf)' });
    await expect(fokusKnopf).toBeFocused();
    await expect(fokusKnopf).toHaveCSS('opacity', '1');
    const kopfKnopf = kopf.getByRole('button', { name: 'In den Papierkorb (Entf)' });
    await designPruefung(page, info, 'email-loeschen-knoepfe', { primaerAktion: kopfKnopf });
    await fokusKnopf.blur();

    // Ein Klick: weg, Meldung mit „Rückgängig“, die nächste Mail ist offen.
    await kopfKnopf.click();
    await expect(page.getByText('E-Mail in den Papierkorb gelegt.')).toBeVisible();
    await expect(zeile(page, 'Anfrage Carport')).toHaveCount(0);
    await expect(kopf.getByRole('heading', { name: 'Anfrage Zaun' })).toBeVisible();
    expect(mit.papierkorb).toEqual([[901]]);
    await designPruefung(page, info, 'email-loeschen-rueckgaengig', { primaerAktion: page.getByRole('button', { name: 'Rückgängig' }) });

    await page.getByRole('button', { name: 'Rückgängig' }).click();
    await expect(page.getByText('E-Mail ist wieder da.')).toBeVisible();
    await expect(zeile(page, 'Anfrage Carport')).toBeVisible();
    expect(mit.zurueck).toEqual([[901]]);

    // Entf löscht die geöffnete Mail – nicht, solange im Suchfeld getippt wird.
    const suchfeld = page.getByRole('searchbox', { name: 'E-Mails durchsuchen' });
    await suchfeld.click();
    await page.keyboard.press('Delete');
    await suchfeld.blur();
    expect(mit.papierkorb).toHaveLength(1);
    await page.keyboard.press('Delete');
    await expect.poll(() => mit.papierkorb).toEqual([[901], [902]]);
    await expect(kopf.getByRole('heading', { name: 'Lieferschein 4711' })).toBeVisible();
});

test('Papierkorb: nichts wird endgültig gelöscht, „Wiederherstellen“ holt zurück', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/emails/trash');

    // Der 30-Tage-Hinweis steht klein am Ende der Liste, ausführlich im (i).
    await expect(page.getByText(AUSGEBLENDET)).toBeVisible();
    await page.getByRole('button', { name: 'Mehr zu: Papierkorb' }).click();
    const infoFenster = page.getByRole('dialog', { name: 'Papierkorb' });
    await expect(infoFenster).toContainText('Danach werden sie ausgeblendet, das Programm löscht keine E-Mail endgültig.');
    await expect(infoFenster).toContainText('Mit „Wiederherstellen“ liegt die E-Mail wieder in ihrem alten Ordner.');
    await designPruefung(page, info, 'email-papierkorb-info', { primaerAktion: page.getByRole('button', { name: 'Mehr zu: Papierkorb' }) });
    await page.keyboard.press('Escape');
    await expect(infoFenster).toHaveCount(0);

    // Geöffnete Mail: sichtbarer Knopf „Wiederherstellen“, nirgends ein Lösch-Knopf, Entf tut nichts.
    await zeile(page, 'Rechnung Zaun').click();
    const kopf = page.getByTestId('email-detail-header');
    await expect(kopf.getByRole('heading', { name: 'Rechnung Zaun' })).toBeVisible();
    const wiederherstellen = kopf.getByRole('button', { name: 'Wiederherstellen' });
    await expect(page.getByRole('button', { name: /Endgültig|In den Papierkorb/ })).toHaveCount(0);
    await kopf.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }).click();
    await expect(page.getByRole('menuitem', { name: 'Weiterleiten' })).toBeVisible();
    await expect(page.getByRole('menuitem', { name: /Endgültig|Papierkorb/ })).toHaveCount(0);
    await page.keyboard.press('Escape');
    await page.keyboard.press('Delete');
    await designPruefung(page, info, 'email-papierkorb-geoeffnet', { primaerAktion: wiederherstellen });
    await expect(page.getByRole('dialog')).toHaveCount(0);
    expect(mit.papierkorb).toEqual([]);

    await wiederherstellen.click();
    await expect.poll(() => mit.zurueck).toEqual([[951]]);
    await expect(page.getByText('E-Mail ist wieder da.')).toBeVisible();
    await expect(zeile(page, 'Rechnung Zaun')).toHaveCount(0);
    await expect(zeile(page, 'Angebot Geländer')).toBeVisible();
    expect(mit.geloescht).toEqual([]);
});

test('Spam: Hinweis „ausgeblendet, nicht gelöscht“ und Absender sperren ohne Löschen', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/emails/spam');
    await expect(page.getByText(AUSGEBLENDET)).toBeVisible();
    await page.getByRole('button', { name: 'Mehr zu: Spam' }).click();
    await expect(page.getByRole('dialog', { name: 'Spam' })).toContainText('eine Sperre des Absenders wird aufgehoben');
    await designPruefung(page, info, 'email-spam-info', { primaerAktion: page.getByRole('button', { name: 'Mehr zu: Spam' }) });
    await page.keyboard.press('Escape');

    await zeile(page, 'Gewinnspiel Werkzeugkoffer').click();
    const kopf = page.getByTestId('email-detail-header');
    await expect(kopf.getByRole('heading', { name: 'Gewinnspiel Werkzeugkoffer' })).toBeVisible();
    await kopf.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }).click();
    await page.getByRole('menuitem', { name: 'Absender sperren' }).click();
    const dialog = page.getByRole('dialog', { name: 'Absender sperren?' });
    await expect(dialog).toContainText('Alle E-Mails von „max.mustermann@example.com“ landen ab jetzt im Spam-Ordner, auch die bereits vorhandenen. Es wird nichts gelöscht.');
    const knopf = dialog.getByRole('button', { name: 'Absender sperren' });
    await designPruefung(page, info, 'email-absender-sperren', { primaerAktion: knopf });
    await knopf.click();
    await expect(page.getByText('Absender gesperrt. Seine E-Mails liegen jetzt im Spam-Ordner.')).toBeVisible();
    expect(mit.gesperrt).toEqual([960]);
    await expect(zeile(page, 'Gewinnspiel Werkzeugkoffer')).toBeVisible();
    expect(mit.geloescht).toEqual([]);
});

const ORDNER = ['inbox', 'sent', 'trash', 'spam', 'newsletter', 'projects', 'offers', 'suppliers'];
const treffer = (von: number, bis: number) => Array.from({ length: bis - von }, (_, i) => {
    const nr = von + i;
    return mail(1000 + nr, `Geländer Müller ${nr + 1}`, ORDNER[nr % ORDNER.length], `2026-10-${String(28 - (nr % 27)).padStart(2, '0')}T09:00:00`);
});

test('Suche: „müller geländer“ in allen Ordnern mit Schildern, Nachladen und Ordner-Modus', async ({ page }, info) => {
    const mit = await vorbereiten(page, params => {
        if (params.get('ordner') === 'inbox') return { eintraege: treffer(0, 1), hatMehr: false, seite: 0, seitenGroesse: 25 };
        return params.get('page') === '0'
            ? { eintraege: treffer(0, 25), hatMehr: true, seite: 0, seitenGroesse: 25 }
            : { eintraege: treffer(25, 28), hatMehr: false, seite: 1, seitenGroesse: 25 };
    });
    await page.goto('/emails/inbox');
    await expect(zeile(page, 'Anfrage Carport')).toBeVisible();

    // Die Ortswahl erscheint, sobald man ins Suchfeld geht.
    const suchfeld = page.getByRole('searchbox', { name: 'E-Mails durchsuchen' });
    await suchfeld.click();
    await page.getByRole('radio', { name: 'Alle Ordner', exact: true }).click();
    await suchfeld.fill('müller geländer');
    await expect(page.getByTestId('such-status')).toHaveText('25+ Treffer');
    await expect(zeile(page, 'Geländer Müller 3').getByTestId('email-ordner-chip')).toHaveText('Liegt in: Papierkorb');
    expect(mit.suche.map(p => [p.get('q'), p.get('ordner'), p.get('page'), p.get('size')])).toEqual([['müller geländer', 'alle', '0', '25']]);
    // Sortieren wirkt nicht auf Suchtreffer, deshalb fehlt das Menü dafür.
    await expect(page.getByRole('button', { name: 'Mehr', exact: true })).toHaveCount(0);
    await designPruefung(page, info, 'email-suche-alle-ordner');

    // Info-Knopf neben dem Umschalter: ganz sichtbar.
    await page.getByRole('button', { name: 'Mehr zu: So sucht das E-Mail-Center' }).click();
    const popover = page.getByRole('dialog', { name: 'So sucht das E-Mail-Center' });
    await expect(popover).toContainText('„wurth“, „wuerth“ und „Würth“ finden dasselbe.');
    await expect(popover).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'email-suche-info');
    await page.keyboard.press('Escape');
    await expect(popover).toBeHidden();

    // Ans Listenende scrollen: Seite 2 kommt dazu.
    await zeile(page, 'Geländer Müller 25').scrollIntoViewIfNeeded();
    await expect(zeile(page, 'Geländer Müller 28')).toBeVisible();
    await expect(page.getByText('Ende der Liste')).toBeVisible();
    expect(mit.suche.map(p => p.get('page'))).toEqual(['0', '1']);

    // Ordner-Modus fragt den geöffneten Ordner, ohne Schilder.
    await page.getByRole('radio', { name: 'Posteingang', exact: true }).click();
    await expect(page.getByTestId('such-status')).toHaveText('1 Treffer');
    expect(mit.suche.at(-1)?.get('ordner')).toBe('inbox');
    await expect(page.getByTestId('email-ordner-chip')).toHaveCount(0);
});
