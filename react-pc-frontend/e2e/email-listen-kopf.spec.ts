import type { Locator, Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung, uebergaengeAusklingenLassen } from './hilfen/design';

/**
 * E-Mail-Center: Kopf über der Mail-Liste mit zwei festen Zeilen. Beim Suchen ersetzt die Ortswahl die zweite Zeile,
 * ohne dass die Liste springt. Nur Dummy-Daten, /api komplett gestubbt.
 */
const basis = {
    type: 'EMAIL', direction: 'IN', recipient: 'info@musterbetrieb.example',
    attachments: [], zuordnungTyp: 'KEINE',
};

const EMAILS = [
    {
        ...basis, id: 901, subject: 'Anfrage Carport', isRead: false,
        fromAddress: 'Max Mustermann <max.mustermann@example.com>',
        body: 'Was kostet ein Carport?', htmlBody: '<p>Was kostet ein Carport?</p>',
        sentAt: '2026-10-12T09:00:00',
    },
    {
        ...basis, id: 902, subject: 'Anfrage Zaun', isRead: false,
        fromAddress: 'Erika Musterfrau <erika.musterfrau@example.com>',
        body: 'Bitte um ein Angebot für einen Zaun.', htmlBody: '<p>Bitte um ein Angebot für einen Zaun.</p>',
        sentAt: '2026-10-12T08:30:00',
    },
    {
        ...basis, id: 903, subject: 'Lieferschein 4711', isRead: true,
        fromAddress: 'Musterhandel GmbH <verkauf@musterhandel.example>',
        body: 'Ihre Ware ist unterwegs.', htmlBody: '<p>Ihre Ware ist unterwegs.</p>',
        sentAt: '2026-10-11T14:00:00',
    },
];

/** Stubbt /api und merkt sich, für welche Ordner „Alle als gelesen markieren“ geschickt wurde. */
async function vorbereiten(page: Page, ordner = 'inbox', ungelesen = 2): Promise<string[]> {
    const alleGelesenFuer: string[] = [];
    const zaehler: Record<string, string> = { inbox: 'inboxCount', unassigned: 'unassignedCount', spam: 'spamCount', newsletter: 'newsletterCount' };
    await page.route('**/api/**', async route => {
        const url = new URL(route.request().url());
        const pfad = url.pathname;
        let body: unknown = [];
        if (pfad.endsWith('/emails/mark-all-read')) {
            alleGelesenFuer.push(url.searchParams.get('folder') ?? '');
            body = { updated: 2 };
        } else if (pfad.endsWith('/emails/stats')) body = { [zaehler[ordner]]: alleGelesenFuer.length ? 0 : ungelesen };
        else if (pfad.endsWith('/emails/suche')) body = { eintraege: EMAILS.slice(0, 2), hatMehr: url.searchParams.get('ordner') === 'alle' };
        else if (pfad.endsWith('/absender-postfaecher')) body = [{ id: 1, emailAdresse: 'info@musterbetrieb.example', anzeigename: null, eigenes: false, hauptpostfach: true }];
        else if (pfad.endsWith(`/emails/${ordner}`)) body = EMAILS;
        await route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
    });
    await page.goto(`/emails/${ordner}`);
    await expect(page.getByTestId('email-listenzeile')).toHaveCount(EMAILS.length);
    return alleGelesenFuer;
}

const kopfVon = (page: Page) => page.getByTestId('email-listen-kopf');
const suchfeldVon = (page: Page) => page.getByRole('searchbox', { name: 'E-Mails durchsuchen' });
const hoehe = async (teil: Locator) => (await teil.boundingBox())!.height;

/** Schmalste Listenspalte (gemerkte Breite im Browser). */
const schmaleSpalte = (page: Page) => page.addInitScript(() => localStorage.setItem('email_center_list_width', '280'));

/** Alles in einer Zeile: kein Umbruch, nichts ragt aus dem Kopf, keine zwei Bedienelemente liegen übereinander. */
async function passtInZweiZeilen(kopf: Locator) {
    const befund = await kopf.evaluate(el => {
        const rahmen = el.getBoundingClientRect();
        const teile = Array.from(el.querySelectorAll('input, [role="radio"], button:not([role="radio"]), [data-testid="such-status"], h2'))
            .filter(teil => !(teil.parentElement?.querySelector('input') && teil.tagName === 'BUTTON')) // X liegt im Suchfeld
            .map(teil => ({ name: teil.getAttribute('aria-label') ?? teil.textContent ?? '', r: teil.getBoundingClientRect() }))
            .filter(teil => teil.r.width > 0);
        // Was in einem Segment nicht gekürzt werden darf, muss ganz darin stehen (sonst liefe es in den Nachbarn).
        const abgeschnitten = Array.from(el.querySelectorAll('[role="radio"]')).filter(radio => {
            const innen = radio.getBoundingClientRect();
            const zeile = document.createRange();
            return Array.from(radio.querySelectorAll('span:not([data-kuerzung-erlaubt])')).some(teil => {
                zeile.selectNodeContents(teil);
                if (teil.querySelector('[data-kuerzung-erlaubt]')) return false;
                const r = zeile.getBoundingClientRect();
                return r.left < innen.left - 0.5 || r.right > innen.right + 0.5;
            });
        }).map(radio => radio.textContent);
        return {
            abgeschnitten,
            draussen: teile.filter(t => t.r.left < rahmen.left || t.r.right > rahmen.right || t.r.bottom > rahmen.bottom).map(t => t.name),
            uebereinander: teile.flatMap((a, i) => teile.slice(i + 1)
                .filter(b => a.r.left < b.r.right - 0.5 && b.r.left < a.r.right - 0.5 && a.r.top < b.r.bottom - 0.5 && b.r.top < a.r.bottom - 0.5)
                .map(b => `${a.name} / ${b.name}`)),
        };
    });
    expect(befund).toEqual({ abgeschnitten: [], draussen: [], uebereinander: [] });
}

for (const schmal of [false, true]) {
    test(`Kopf ist normal und beim Suchen gleich hoch${schmal ? ', auch bei 280 px' : ''}`, async ({ page }, info) => {
        if (schmal) await schmaleSpalte(page);
        await vorbereiten(page);
        const kopf = kopfVon(page);
        const name = `email-kopf-${schmal ? 'schmal' : 'breit'}`;
        await expect(kopf.getByRole('radio', { name: 'Ungelesen 2' })).toBeVisible();
        await uebergaengeAusklingenLassen(page);
        if (schmal) expect((await kopf.boundingBox())!.width).toBeLessThanOrEqual(280);
        const normal = await hoehe(kopf);
        expect(normal).toBeLessThanOrEqual(92);
        await passtInZweiZeilen(kopf);
        // Absender, Betreff und Vorschau kürzt die Liste gewollt, deshalb ohne die Kürzungsprüfung.
        await designPruefung(page, info, `${name}-normal`, { primaerAktion: suchfeldVon(page), strengePruefungen: false });

        await suchfeldVon(page).click();
        await kopf.getByRole('radio', { name: 'Alle Ordner' }).click();
        await expect(suchfeldVon(page)).toBeFocused();
        await suchfeldVon(page).fill('Carport');
        await expect(kopf.getByTestId('such-status')).toHaveText('2+ Treffer');
        await uebergaengeAusklingenLassen(page);
        expect(await hoehe(kopf)).toBe(normal);
        await passtInZweiZeilen(kopf);
        await designPruefung(page, info, `${name}-suche`, { strengePruefungen: false });

        // Escape: zurück im Ordner. Die normale Zeile kommt, sobald man das Feld verlässt.
        await page.keyboard.press('Escape');
        await expect(kopf.getByRole('radio', { name: 'Posteingang' })).toBeChecked();
        await page.getByTestId('email-listenzeile').first().click();
        await expect(kopf.getByRole('radio', { name: /^Ungelesen/ })).toBeVisible();
        expect(await hoehe(kopf)).toBe(normal);
    });
}

test('Eine große Zahl bei „Ungelesen“ passt bei 280 px', async ({ page }, info) => {
    await schmaleSpalte(page);
    await vorbereiten(page, 'inbox', 1234);
    const kopf = kopfVon(page);
    await expect(kopf.getByRole('radio', { name: 'Ungelesen 999+' })).toBeVisible();
    await uebergaengeAusklingenLassen(page);
    await passtInZweiZeilen(kopf);
    await designPruefung(page, info, 'email-kopf-viele-ungelesene', { strengePruefungen: false });
});

/** Unter Linux und Windows ist die Systemschrift breiter als auf dem Mac; hier gut 15 % breiter nachgestellt. */
const breiteSchrift = (page: Page) => page.addStyleTag({ content: '[data-testid="email-listen-kopf"] * { letter-spacing: 0.09em !important; }' });

for (const [ungelesen, name] of [[2, 'Ungelesen 2'], [120, 'Ungelesen 120'], [1234, 'Ungelesen 999+']] as const) {
    test(`Mit breiterer Schrift passt „${name}“ bei 280 px, auch beim Suchen`, async ({ page }, info) => {
        await schmaleSpalte(page);
        await vorbereiten(page, 'inbox', ungelesen);
        const kopf = kopfVon(page);
        const filter = kopf.getByRole('radio', { name, exact: true });
        await expect(filter).toHaveAttribute('title', name);
        const normal = await hoehe(kopf);
        await breiteSchrift(page);
        await uebergaengeAusklingenLassen(page);
        expect(await hoehe(kopf)).toBe(normal);
        await passtInZweiZeilen(kopf);
        await designPruefung(page, info, `email-kopf-breite-schrift-${ungelesen}`, { strengePruefungen: false });

        await suchfeldVon(page).fill('Carport');
        await kopf.getByRole('radio', { name: 'Alle Ordner' }).click();
        await expect(kopf.getByTestId('such-status')).toHaveText('2+ Treffer');
        await uebergaengeAusklingenLassen(page);
        expect(await hoehe(kopf)).toBe(normal);
        await passtInZweiZeilen(kopf);
        await designPruefung(page, info, `email-kopf-breite-schrift-suche-${ungelesen}`, { strengePruefungen: false });
    });
}

test('Lange Ordnernamen passen bei 280 px in beide Ansichten', async ({ page }, info) => {
    await schmaleSpalte(page);
    await vorbereiten(page, 'unassigned');
    const kopf = kopfVon(page);
    await passtInZweiZeilen(kopf);
    await suchfeldVon(page).fill('Carport');
    await expect(kopf.getByTestId('such-status')).toHaveText('2 Treffer');
    await expect(kopf.getByRole('radio', { name: 'Nicht zugeordnet' })).toBeChecked();
    await uebergaengeAusklingenLassen(page);
    await passtInZweiZeilen(kopf);
    await designPruefung(page, info, 'email-kopf-langer-ordner', { strengePruefungen: false });

    // Am Ende der Treffer geht es weiter in alle Ordner.
    await page.getByRole('button', { name: 'In allen Ordnern suchen' }).click();
    await expect(kopf.getByRole('radio', { name: 'Alle Ordner' })).toBeChecked();
    await expect(kopf.getByTestId('such-status')).toHaveText('2+ Treffer');
});

test('Mit der Tastatur: Tab führt am leeren Suchfeld vorbei zu Filter, (i) und „Mehr“, Escape beendet die Suche', async ({ page }) => {
    await vorbereiten(page);
    const kopf = kopfVon(page);
    await suchfeldVon(page).focus();
    await page.keyboard.type('Zaun');
    await expect(kopf.getByRole('radio', { name: 'Posteingang' })).toBeChecked();
    await page.keyboard.press('Escape');
    await expect(suchfeldVon(page)).toHaveValue('');
    await page.keyboard.press('Escape');
    await expect(suchfeldVon(page)).toBeFocused();
    await expect(kopf.getByRole('radio', { name: 'Alle', exact: true })).toBeVisible();
    for (const ziel of [kopf.getByRole('button', { name: 'E-Mails abrufen' }), kopf.getByRole('radio', { name: 'Alle', exact: true }),
        kopf.getByRole('button', { name: 'Mehr zu: Posteingang' }), kopf.getByRole('button', { name: 'Mehr', exact: true })]) {
        await page.keyboard.press('Tab');
        await expect(ziel).toBeFocused();
    }
});

test('„Älteste zuerst“ bei halb geladener Liste passt bei 280 px in eine Zeile', async ({ page }, info) => {
    await schmaleSpalte(page);
    await vorbereiten(page);
    // Erst ab 50 E-Mails je Seite gibt es mehr zu laden; die nächste Seite bleibt aus.
    await page.route('**/api/emails/inbox?*', route => new URL(route.request().url()).searchParams.get('offset') === '0'
        ? route.fulfill({ json: Array.from({ length: 50 }, (_, i) => ({ ...EMAILS[2], id: 2000 + i, subject: `Lieferschein ${i + 1}` })) })
        : undefined);
    await page.reload();
    await expect(page.getByTestId('email-listenzeile')).toHaveCount(50);
    await page.getByRole('button', { name: 'Mehr', exact: true }).click();
    await page.getByRole('menuitemradio', { name: 'Älteste zuerst' }).click();
    const text = page.getByRole('status').filter({ hasText: 'Älteste der geladenen E-Mails zuerst' });
    await expect(text).toBeVisible();
    await uebergaengeAusklingenLassen(page);
    expect(await hoehe(text)).toBeLessThanOrEqual(18);
    await expect(page.getByRole('button', { name: 'Neueste zuerst' })).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'email-kopf-aelteste-geladene', { strengePruefungen: false });
});

test('Menü „Mehr“: alles als gelesen markieren und Reihenfolge umdrehen', async ({ page }, info) => {
    const alleGelesenFuer = await vorbereiten(page);
    const mehr = page.getByRole('button', { name: 'Mehr', exact: true });
    await mehr.click();
    await expect(page.getByRole('menuitemradio', { name: 'Neueste zuerst' })).toBeChecked();
    await designPruefung(page, info, 'email-kopf-menue', { strengePruefungen: false });
    await page.getByRole('menuitem', { name: 'Alle als gelesen markieren' }).click();
    await expect.poll(() => alleGelesenFuer).toEqual(['inbox']);
    await expect(page.getByText('2 E-Mails als gelesen markiert')).toBeVisible();
    await expect(kopfVon(page).getByRole('radio', { name: 'Ungelesen', exact: true })).toBeVisible();

    await mehr.click();
    await page.getByRole('menuitemradio', { name: 'Älteste zuerst' }).click();
    await expect(page.getByRole('status').filter({ hasText: 'Älteste E-Mails zuerst' })).toBeVisible();
    await expect(page.getByTestId('email-listenzeile').first()).toContainText('Lieferschein 4711');
    await designPruefung(page, info, 'email-kopf-aelteste-zuerst', { strengePruefungen: false });
    await page.getByRole('button', { name: 'Neueste zuerst' }).click();
    await expect(page.getByTestId('email-listenzeile').first()).toContainText('Anfrage Carport');
});

// Spam hat den längsten Text: Er muss auch auf einem kleinen Bildschirm ganz zu sehen sein.
for (const ordner of ['spam', 'newsletter', 'inbox']) {
    test(`Das (i) im Ordner ${ordner} ist bei 800 px Höhe ganz zu sehen`, async ({ page }, info) => {
        await page.setViewportSize({ width: 1280, height: 800 });
        await vorbereiten(page, ordner);
        await kopfVon(page).getByRole('button', { name: /^Mehr zu: / }).click();
        const fenster = page.getByRole('dialog');
        await expect(fenster).toContainText('ihre Glocke meldet sie weiter');
        await expect(fenster).toContainText('ungefähr jede Minute');
        await uebergaengeAusklingenLassen(page);
        await expect(fenster).toBeInViewport({ ratio: 1 });
        // Nichts ist im Fenster selbst weggescrollt.
        expect(await fenster.evaluate(el => el.scrollHeight - el.clientHeight)).toBeLessThanOrEqual(0);
        await designPruefung(page, info, `email-kopf-info-${ordner}`, { strengePruefungen: false });
    });
}
