import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/**
 * Spam-Erkennung (#387): Ist sich die Prüfung unsicher, bleibt die Mail im Posteingang mit dem Hinweis
 * „Vielleicht Spam“. Glocke → gefilterter Posteingang → Hinweis → „Kein Spam“ bzw. „Ist Spam“; in den
 * KI-Einstellungen Schalter, Tagesgrenze und Auswertung. /api komplett gestubbt, nur Dummy-Daten.
 */
const mail = (id: number, subject: string, teil: Record<string, unknown> = {}) => ({
    id, subject, folder: 'inbox', type: 'EMAIL', direction: 'IN', recipient: 'info@musterbetrieb.example', attachments: [],
    zuordnungTyp: 'KEINE', isRead: true, sentAt: `2026-12-${String(id % 28 + 1).padStart(2, '0')}T09:00:00`,
    fromAddress: 'Max Mustermann <max.mustermann@example.com>', body: 'Hallo', htmlBody: '<p>Hallo</p>',
    spamVerdacht: false, spamVerdachtGrund: null, ...teil,
});

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Posteingang mit zwei Verdachtsfällen und einer normalen Mail; die Endpunkte verhalten sich wie der Server. */
async function vorbereiten(page: Page) {
    const mails = [
        mail(970, 'Konto gesperrt', { fromAddress: 'Sparkasse <service@example.com>', spamVerdacht: true, spamVerdachtGrund: 'Der Absendername passt nicht zur Adresse.' }),
        mail(971, 'Rechnung offen', { spamVerdacht: true, spamVerdachtGrund: 'Die KI war sich nicht sicher.' }),
        mail(972, 'Anfrage Geländer'),
    ];
    const mit = { listenAufrufe: [] as string[], keinSpam: [] as number[], spam: [] as number[] };
    await page.route('**/api/**', async route => {
        const anfrage = route.request();
        const url = new URL(anfrage.url());
        const pfad = url.pathname;
        const keinSpam = /\/api\/emails\/(\d+)\/mark-not-spam$/.exec(pfad);
        if (keinSpam) {
            const m = mails.find(x => x.id === Number(keinSpam[1]));
            if (m) Object.assign(m, { spamVerdacht: false, spamVerdachtGrund: null });
            mit.keinSpam.push(Number(keinSpam[1]));
            return json(route, {});
        }
        const spam = /\/api\/emails\/(\d+)\/mark-spam$/.exec(pfad);
        if (spam) {
            mit.spam.push(Number(spam[1]));
            mails.splice(mails.findIndex(x => x.id === Number(spam[1])), 1);
            return json(route, {});
        }
        if (pfad === '/api/emails/inbox') {
            mit.listenAufrufe.push(url.search);
            return json(route, url.searchParams.get('verdacht') === 'true' ? mails.filter(m => m.spamVerdacht) : mails);
        }
        if (pfad === '/api/emails/stats') return json(route, { inboxCount: 0, inboxTotal: mails.length });
        if (pfad === '/api/emails/drafts/count') return json(route, { count: 0 });
        if (pfad.endsWith('/absender-postfaecher')) return json(route, [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }]);
        const thread = /\/api\/emails\/(\d+)\/thread$/.exec(pfad);
        if (thread) { const m = mails.find(x => x.id === Number(thread[1])); return json(route, { rootEmailId: m?.id, focusedEmailId: m?.id, emails: [m] }); }
        const detail = /\/api\/emails\/(\d+)$/.exec(pfad);
        if (detail) return json(route, mails.find(x => x.id === Number(detail[1])) ?? {});
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max', displayName: 'Max Mustermann', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') {
            const offen = mails.filter(m => m.spamVerdacht).length;
            return json(route, {
                totalCount: offen,
                categories: offen ? [{ type: 'EMAILS_SPAM_VERDACHT', label: 'Vielleicht Spam', count: offen, icon: 'ShieldAlert', link: '/emails/inbox?verdacht=true' }] : [],
                recentItems: [],
            });
        }
        return json(route, []);
    });
    return mit;
}

const zeile = (page: Page, betreff: string) => page.getByTestId('email-listenzeile').filter({ hasText: betreff });

test('Glocke → „Vielleicht Spam“ → Hinweis lesen → „Kein Spam“ nimmt nur den Hinweis weg', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/benachrichtigungen');

    const post = inhalt(page).getByRole('region', { name: 'Posteingänge' });
    await post.getByRole('button', { name: 'Vielleicht Spam: zur Übersicht' }).click();
    await expect(page).toHaveURL(/\/emails\/inbox\?verdacht=true$/);
    await expect(page.getByRole('status').filter({ hasText: 'Nur E-Mails mit „Vielleicht Spam“' })).toBeVisible();
    await expect(page.getByTestId('email-listenzeile')).toHaveCount(2);
    await expect(zeile(page, 'Anfrage Geländer')).toHaveCount(0);
    expect(mit.listenAufrufe.at(-1)).toContain('verdacht=true');
    await expect(zeile(page, 'Konto gesperrt').getByTestId('verdacht-schild')).toHaveText('Vielleicht Spam');

    await zeile(page, 'Konto gesperrt').click();
    await expect(page).toHaveURL(/\/emails\/inbox\/970\?verdacht=true$/);
    const hinweis = page.getByRole('note', { name: 'Vielleicht Spam' });
    await expect(hinweis).toContainText('Der Absendername passt nicht zur Adresse.');
    const keinSpam = hinweis.getByRole('button', { name: 'Kein Spam' });
    await designPruefung(page, info, 'email-vielleicht-spam-hinweis', { primaerAktion: keinSpam });

    await hinweis.getByRole('button', { name: 'Mehr zu: Vielleicht Spam' }).click();
    const infoFenster = page.getByRole('dialog', { name: 'Vielleicht Spam' });
    await expect(infoFenster).toContainText('Gelöscht wird in beiden Fällen nichts');
    await expect(infoFenster).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'email-vielleicht-spam-info');
    await page.keyboard.press('Escape');
    await expect(infoFenster).toHaveCount(0);

    const aufrufeVorher = mit.listenAufrufe.length;
    await keinSpam.click();
    await expect(page.getByText('Hinweis entfernt. Die E-Mail bleibt im Posteingang.')).toBeVisible();
    await expect(hinweis).toHaveCount(0);
    await expect(zeile(page, 'Konto gesperrt').getByTestId('verdacht-schild')).toHaveCount(0);
    expect(mit.keinSpam).toEqual([970]);
    // Ohne Neuladen der ganzen Liste: kein weiterer Listenaufruf.
    expect(mit.listenAufrufe.length).toBe(aufrufeVorher);

    await page.getByRole('button', { name: 'Alle E-Mails zeigen' }).click();
    await expect(page).toHaveURL(/\/emails\/inbox\/970$/);
    await expect(zeile(page, 'Anfrage Geländer')).toBeVisible();
});

test('Posteingang: Filter „Vielleicht Spam“ einschalten, „Ist Spam“ legt die Mail in den Spam', async ({ page }, info) => {
    const mit = await vorbereiten(page);
    await page.goto('/emails/inbox');
    await expect(zeile(page, 'Anfrage Geländer')).toBeVisible();

    await page.getByRole('button', { name: 'Mehr', exact: true }).click();
    const filter = page.getByRole('menuitem', { name: 'Nur „Vielleicht Spam“ zeigen' });
    await designPruefung(page, info, 'email-posteingang-verdacht-filter', { primaerAktion: filter });
    await filter.click();
    await expect(page).toHaveURL(/\/emails\/inbox\?verdacht=true$/);
    await expect(page.getByTestId('email-listenzeile')).toHaveCount(2);

    await zeile(page, 'Rechnung offen').click();
    const hinweis = page.getByRole('note', { name: 'Vielleicht Spam' });
    await expect(hinweis).toContainText('Die KI war sich nicht sicher.');
    await hinweis.getByRole('button', { name: 'Ist Spam' }).click();
    await expect(page.getByText('Als Spam markiert.')).toBeVisible();
    expect(mit.spam).toEqual([971]);
    await expect(zeile(page, 'Rechnung offen')).toHaveCount(0);
    await expect(page.getByTestId('email-listenzeile')).toHaveCount(1);
});

test('KI-Einstellungen: Spam-Prüfung mit Tagesgrenze und Auswertung der letzten 30 Tage', async ({ page }, info) => {
    const geaendert: unknown[] = [];
    const spamFunktion = {
        funktion: 'SPAM_PRUEFUNG', name: 'Unklare E-Mails auf Spam prüfen', braucht: ['TEXT'], status: 'AKTIV',
        anbieter: 'MISTRAL', anbieterName: 'Mistral', modell: 'mistral-small-latest', hinweis: null, eigeneWahl: null,
        brauchtZustimmung: true, zugestimmt: true, tageslimit: 200, heuteVerbraucht: 12,
    };
    const stand = () => ({
        anbieter: 'MISTRAL', ersatzErlaubt: true, verschluesselungBereit: true,
        anbieterListe: [{
            typ: 'MISTRAL', name: 'Mistral', beschreibung: 'Europäischer Anbieter.', datenstandort: 'EU', schluesselGesetzt: true,
            schluesselNichtLesbar: false, schluesselVerschluesselt: true, faehigkeiten: ['TEXT', 'BILD', 'PDF'],
            modelle: [{ stufe: 'STANDARD', modell: 'mistral-small-latest', standardModell: 'mistral-small-latest' }],
        }],
        funktionen: [spamFunktion],
    });
    await page.route('**/api/**', route => json(route, {}));
    await page.route('**/api/auth/me', route => json(route, {
        id: 1, displayName: 'Max Mustermann', username: 'max', active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false, kiAktiv: true,
    }));
    await page.route('**/api/notifications/summary**', route => json(route, { totalCount: 0, categories: [], recentItems: [] }));
    await page.route('**/api/telefon/berechtigung', route => json(route, { darfTelefonSehen: false }));
    await page.route('**/api/settings/anfrage-funnel-spamfilter', route => json(route, { aktiv: true }));
    await page.route('**/api/settings/ki', route => json(route, stand()));
    await page.route('**/api/settings/ki/funktionen/SPAM_PRUEFUNG/tageslimit', route => {
        const body = route.request().postDataJSON() as { tageslimit: number };
        geaendert.push(body);
        spamFunktion.tageslimit = body.tageslimit;
        return json(route, stand());
    });
    await page.route('**/api/emails/spam-auswertung?tage=30', route => json(route, {
        tage: 30, istSpamVonHand: 4, keinSpamVonHand: 1, automatischSpam: 57, kiPruefungen: 23, vielleichtSpamOffen: 2,
    }));

    await page.goto('/einstellungen#ki/funktionen');
    const spam = page.getByRole('list', { name: 'KI-Funktionen' }).getByRole('listitem', { name: 'Unklare E-Mails auf Spam prüfen' });
    await expect(spam.getByRole('switch', { name: 'Einschalten' })).toHaveAttribute('aria-checked', 'true');
    await expect(spam.getByText('Heute geprüft: 12 von 200')).toBeVisible();
    const auswertung = spam.getByRole('list', { name: 'Erkennung in den letzten 30 Tagen' });
    await expect(auswertung).toContainText('Automatisch aussortiert57');
    await spam.scrollIntoViewIfNeeded();

    const feld = spam.getByRole('textbox', { name: 'Höchstens so viele Prüfungen pro Tag' });
    await feld.fill('500');
    const speichern = spam.getByRole('button', { name: 'Grenze speichern' });
    await designPruefung(page, info, 'ki-spam-pruefung', { primaerAktion: speichern });
    await speichern.click();
    await expect(page.getByText('Höchstens 500 Prüfungen pro Tag gespeichert.')).toBeVisible();
    expect(geaendert).toEqual([{ tageslimit: 500 }]);
    await expect(spam.getByText('Heute geprüft: 12 von 500')).toBeVisible();

    await spam.getByRole('button', { name: 'Mehr zu: Unklare E-Mails auf Spam prüfen' }).click();
    const infoFenster = page.getByRole('dialog', { name: 'Unklare E-Mails auf Spam prüfen' });
    await expect(infoFenster).toContainText('E-Mails von bekannten Kunden und Lieferanten gehen nie an die KI.');
    await expect(infoFenster).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'ki-spam-pruefung-info');
});
