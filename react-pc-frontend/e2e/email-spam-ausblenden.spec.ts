import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/**
 * Spam-Einordnung, Paket 2 (#386): Spam, Newsletter und Papierkorb blenden nach 30 Tagen aus (der Server liefert
 * nur die letzten 30 Tage), ein Satz am Listenende und das (i) erklären das; ein Satz Einordnungs-Knöpfe in Kopf und Sammelleiste;
 * die Glocke kennt Spam und Newsletter nicht mehr. /api komplett gestubbt, nur Dummy-Daten.
 */
const mail = (id: number, subject: string, folder: string) => ({
    id, subject, folder, type: 'EMAIL', direction: 'IN', recipient: 'info@musterbetrieb.example', attachments: [],
    zuordnungTyp: 'KEINE', isRead: true, sentAt: `2026-12-${String(id % 28 + 1).padStart(2, '0')}T09:00:00`,
    fromAddress: 'Max Mustermann <max.mustermann@example.com>', body: 'Hallo', htmlBody: '<p>Hallo</p>',
});
const SPAM = [mail(960, 'Gewinnspiel Werkzeugkoffer', 'spam'), mail(961, 'Ihr Paket wartet', 'spam')];

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Stubbt /api; „Kein Spam“ nimmt die Mail aus dem Spam-Ordner, wie es der Server tut. */
async function vorbereiten(page: Page) {
    const keinSpam: number[] = [];
    const erledigtKategorien: unknown[] = [];
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const nichtSpam = /\/api\/emails\/(\d+)\/mark-not-spam$/.exec(pfad);
        if (nichtSpam) { keinSpam.push(Number(nichtSpam[1])); return json(route, {}); }
        if (pfad === '/api/emails/spam') return json(route, SPAM.filter(m => !keinSpam.includes(m.id)));
        if (pfad === '/api/emails/stats') return json(route, { spamCount: 0, spamTotal: SPAM.length - keinSpam.length });
        if (pfad === '/api/emails/drafts/count') return json(route, { count: 0 });
        if (pfad.endsWith('/absender-postfaecher')) return json(route, [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }]);
        const thread = /\/api\/emails\/(\d+)\/thread$/.exec(pfad);
        if (thread) { const m = SPAM.find(x => x.id === Number(thread[1])); return json(route, { rootEmailId: m?.id, focusedEmailId: m?.id, emails: [m] }); }
        const detail = /\/api\/emails\/(\d+)$/.exec(pfad);
        if (detail) return json(route, SPAM.find(x => x.id === Number(detail[1])) ?? {});
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/erledigt/kategorien' && anfrage.method() === 'POST') {
            erledigtKategorien.push(anfrage.postDataJSON());
            return json(route, { erledigt: 3, ids: ['EMAIL:901', 'EMAIL:902', 'EMAIL:903'] });
        }
        if (pfad === '/api/notifications/summary') {
            // So antwortet der Server seit #386: ohne EMAILS_SPAM und EMAILS_NEWSLETTER.
            const offen = erledigtKategorien.length === 0;
            return json(route, offen ? {
                totalCount: 3,
                categories: [{ type: 'EMAILS', label: 'Ungelesene E-Mails', count: 3, icon: 'Mail', link: '/emails/inbox' }],
                recentItems: [{ id: 'EMAIL:901', type: 'EMAIL', title: 'Anfrage Carport', subtitle: 'Von: Max Mustermann', timestamp: '2026-12-12T09:00:00', link: '/emails/inbox/901' }],
            } : { totalCount: 0, categories: [], recentItems: [] });
        }
        return json(route, []);
    });
    return { keinSpam, erledigtKategorien };
}

const zeile = (page: Page, betreff: string) => page.getByTestId('email-listenzeile').filter({ hasText: betreff });

test('Spam-Ordner: Hinweis auf 30 Tage, Info und „Kein Spam“ in Kopf und Sammelleiste', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/emails/spam');

    await expect(page.getByText('Ältere E-Mails sind nach 30 Tagen ausgeblendet. Gelöscht ist nichts, die Suche findet sie.')).toBeVisible();
    await page.getByRole('button', { name: 'Mehr zu: Spam' }).click();
    const infoFenster = page.getByRole('dialog', { name: 'Spam' });
    await expect(infoFenster).toContainText('Nach 30 Tagen werden E-Mails hier ausgeblendet, gelöscht wird nichts.');
    await expect(infoFenster).toContainText('Ältere E-Mails findest du weiter über die Suche.');
    await expect(infoFenster).toContainText('kommen seine automatisch aussortierten E-Mails von selbst zurück');
    await expect(infoFenster).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'email-spam-30-tage-info');
    await page.keyboard.press('Escape');
    await expect(infoFenster).toHaveCount(0);

    // Zwei markiert: dieselben Einordnungs-Knöpfe wie im Kopf, im Spam-Ordner nur „Kein Spam“.
    await zeile(page, 'Gewinnspiel Werkzeugkoffer').click();
    await expect(page.getByTestId('email-detail-header').getByRole('heading', { name: 'Gewinnspiel Werkzeugkoffer' })).toBeVisible();
    await zeile(page, 'Ihr Paket wartet').click({ modifiers: ['ControlOrMeta'] });
    const keinSpam = page.getByRole('button', { name: 'Kein Spam (2)' });
    await expect(keinSpam).toBeVisible();
    await expect(page.getByRole('button', { name: /Als Spam markieren|Kein Newsletter/ })).toHaveCount(0);
    await designPruefung(page, info, 'email-spam-sammelleiste', { primaerAktion: keinSpam });

    await keinSpam.click();
    await expect(page.getByText('2 E-Mails liegen wieder im Posteingang.')).toBeVisible();
    expect([...mit.keinSpam].sort()).toEqual([960, 961]);
    await expect(page.getByTestId('email-listenzeile')).toHaveCount(0);
});

test('Glocke und Benachrichtigungen ohne Spam und Newsletter: „Alle als gelesen markieren“ schickt nur Posteingangs-Kategorien', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/benachrichtigungen');

    const glocke = page.getByRole('button', { name: /^Benachrichtigungen/ });
    await expect(glocke).toHaveAccessibleName('Benachrichtigungen: 0 zu tun, 3 Neuigkeiten');
    const neu = inhalt(page).getByRole('region', { name: 'Neuigkeiten' });
    await neu.getByRole('button', { name: /^3 ungelesene E-Mails/ }).click();
    await expect(neu.getByText('Anfrage Carport')).toBeVisible();
    await expect(inhalt(page).getByText(/Spam|Newsletter/)).toHaveCount(0);
    const erledigt = neu.getByRole('button', { name: 'Alle als gelesen markieren' });
    await designPruefung(page, info, 'benachrichtigungen-ohne-spam', { primaerAktion: erledigt });

    await erledigt.click();
    await expect.poll(() => mit.erledigtKategorien).toEqual([{ kategorien: ['EMAILS'] }]);
});
