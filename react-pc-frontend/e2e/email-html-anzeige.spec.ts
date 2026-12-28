import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { PIXEL_PNG } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/*
 * Fehlerbild: Newsletter blieben lange nur 150 px hoch und waren abgeschnitten, weil die Höhe erst nach dem
 * letzten externen Bild gemessen wurde. Bilder in diesen Mails antworten deshalb absichtlich nie.
 * Nur Dummy-Daten (DSGVO).
 */

const LETZTER_ABSATZ = 'Bis bald, dein Team vom Musterhandel';
const BILD = '/zz-newsletter/bild.png';

const newsletter = `<html><head><title>Winteraktion</title></head><body><table width="600" align="center">
    <tr><td><img src="${BILD}" width="1" height="1" alt=""><h1>Winteraktion für Metallbauer</h1>
    <p>Hallo Max Mustermann, bis Ende Januar gibt es Handläufe aus Edelstahl zum Sonderpreis.</p>
    <img src="${BILD}" width="560" height="200" alt="Handlauf aus Edelstahl"></td></tr>
    ${Array.from({ length: 12 }, (_, i) => `<tr><td><h2>Angebot ${i + 1}</h2><p>Rohr 42,4 mm, geschliffen, Länge 6 m. Passt zu allen Haltern aus dem Musterkatalog.
    Lieferung frei Baustelle ab drei Stück, Zuschnitt auf Wunsch.</p></td></tr>`).join('')}
    <tr><td><p>${LETZTER_ABSATZ}</p></td></tr></table></body></html>`;

const mail = (id: number, subject: string, htmlBody: string) => ({
    id, type: 'EMAIL', direction: 'IN', subject, sender: 'Musterhandel', fromAddress: '"Musterhandel" <news@example.com>',
    recipient: 'info@musterbetrieb.example', sentAt: `2026-12-1${id % 10}T09:00:00`, htmlBody, snippet: subject, body: subject,
    isRead: true, attachments: [], zuordnungTyp: 'KEINE',
});

interface Stub { verlaufAbrufe: number[]; haengendeBilder: Route[]; gibVerlaufFrei: () => void }

/** `verlaufWartet`: Der Verlauf kommt erst nach `gibVerlaufFrei()`. Bilder antworten nie von selbst. */
async function oeffneCenter(page: Page, mails: ReturnType<typeof mail>[], { verlaufWartet = false } = {}): Promise<Stub> {
    let gibVerlaufFrei = () => {};
    const frei = verlaufWartet ? new Promise<void>(fertig => { gibVerlaufFrei = fertig; }) : Promise.resolve();
    const stub: Stub = { verlaufAbrufe: [], haengendeBilder: [], gibVerlaufFrei: () => gibVerlaufFrei() };
    await page.route('**/zz-newsletter/**', route => { stub.haengendeBilder.push(route); });
    await page.route('**/api/**', async route => {
        const pathname = new URL(route.request().url()).pathname;
        const [, id, verlauf] = /^\/api\/emails\/(\d+)(\/thread)?$/.exec(pathname) ?? [];
        const gewaehlt = mails.find(m => m.id === Number(id));
        let body: unknown = [];
        if (gewaehlt && verlauf) {
            stub.verlaufAbrufe.push(gewaehlt.id);
            await frei;
            body = { rootEmailId: gewaehlt.id, focusedEmailId: gewaehlt.id, emails: [gewaehlt] };
        } else if (gewaehlt) body = gewaehlt;
        else if (pathname === '/api/emails/inbox') body = mails.map(m => ({ ...m, htmlBody: undefined }));
        else if (pathname === '/api/emails/stats') body = { inboxCount: mails.length, sentCount: 0, trashCount: 0, spamCount: 0, unassignedCount: 0 };
        await route.fulfill({ contentType: 'application/json', body: JSON.stringify(body) });
    });
    // Ohne Animation springt der Verlauf sofort an seine Stelle.
    await page.emulateMedia({ reducedMotion: 'reduce' });
    await page.goto('/emails/inbox');
    await expect(zeile(page, mails[0].subject)).toBeVisible();
    return stub;
}

const zeile = (page: Page, betreff: string) => page.getByTestId('email-listenzeile').filter({ hasText: betreff });
const rahmen = (page: Page) => page.locator('iframe[title="Inhalt der E-Mail"]');
const imRahmen = (page: Page) => page.frameLocator('iframe[title="Inhalt der E-Mail"]');
/** Rahmenhöhe und wie weit der Inhalt unten übersteht (0 = nichts abgeschnitten). */
const masse = (page: Page) => rahmen(page).evaluate((el: HTMLIFrameElement) => ({
    hoehe: el.clientHeight, abgeschnitten: Math.max(0, el.contentDocument!.documentElement.scrollHeight - el.clientHeight),
}));

test('Newsletter steht sofort in voller Höhe da, auch wenn seine Bilder nie laden', async ({ page }, testInfo) => {
    const stub = await oeffneCenter(page, [mail(701, 'Winteraktion', newsletter)]);
    await zeile(page, 'Winteraktion').click();

    await expect(imRahmen(page).getByText(LETZTER_ABSATZ)).toBeVisible();
    const { hoehe, abgeschnitten } = await masse(page);
    expect(hoehe).toBeGreaterThan(1000);
    expect(abgeschnitten).toBe(0);
    expect(stub.haengendeBilder.length).toBeGreaterThan(0);

    // Der Verlauf beginnt am Anfang der Mail, nicht mittendrin.
    await expect(page.getByRole('button', { name: 'Nachricht von Musterhandel einklappen' })).toBeInViewport();
    await designPruefung(page, testInfo, 'email-html-newsletter', { primaerAktion: page.getByRole('button', { name: 'Antworten' }).first() });

    await imRahmen(page).getByText(LETZTER_ABSATZ).scrollIntoViewIfNeeded();
    await expect(imRahmen(page).getByText(LETZTER_ABSATZ)).toBeInViewport();
});

test('Spät geladene Bilder passen die Höhe nach, ohne dass der Verlauf springt', async ({ page }) => {
    const ohneMass = newsletter.replace(LETZTER_ABSATZ, `${LETZTER_ABSATZ}</p><img src="${BILD}" style="width:300px" alt=""><p>`);
    const stub = await oeffneCenter(page, [mail(701, 'Winteraktion', ohneMass)]);
    await zeile(page, 'Winteraktion').click();
    await expect(imRahmen(page).getByText(LETZTER_ABSATZ)).toBeVisible();
    const vorher = (await masse(page)).hoehe;

    const verlauf = page.getByTestId('email-verlauf');
    await verlauf.evaluate(el => { el.scrollTop = 400; });
    await verlauf.evaluate(el => {
        const w = window as unknown as { zzScroll: number[] };
        w.zzScroll = [];
        el.addEventListener('scroll', () => w.zzScroll.push(el.scrollTop));
    });
    const png = Buffer.from(PIXEL_PNG.split(',')[1], 'base64');
    await Promise.all(stub.haengendeBilder.map(route => route.fulfill({ contentType: 'image/png', body: png })));

    await expect.poll(async () => (await masse(page)).hoehe).toBeGreaterThan(vorher + 200);
    expect((await masse(page)).abgeschnitten).toBe(0);
    expect(await verlauf.evaluate(el => el.scrollTop)).toBe(400);
    expect((await page.evaluate(() => (window as unknown as { zzScroll: number[] }).zzScroll)).filter(top => top !== 400)).toEqual([]);
});

test('Platzhalter sieht aus wie die Mail, die danach kommt', async ({ page }, testInfo) => {
    const stub = await oeffneCenter(page, [mail(701, 'Winteraktion', newsletter)], { verlaufWartet: true });
    await zeile(page, 'Winteraktion').click();
    const platzhalter = page.getByTestId('verlauf-laedt');
    await expect(platzhalter).toBeVisible();
    await expect(page.getByRole('status').filter({ hasText: 'E-Mail wird geladen' })).toBeAttached();
    await designPruefung(page, testInfo, 'email-html-laedt');
    const karteLaedt = (await page.getByTestId('verlauf-laedt-karte').boundingBox())!;
    const kopfLaedt = (await page.getByTestId('verlauf-laedt-karte').locator('> div').first().boundingBox())!;

    stub.gibVerlaufFrei();
    const kopf = page.getByRole('button', { name: 'Nachricht von Musterhandel einklappen' });
    await expect(kopf).toBeVisible();
    await expect(platzhalter).toHaveCount(0);
    const kopfDa = (await kopf.boundingBox())!;
    const karteDa = (await kopf.locator('..').boundingBox())!;
    for (const [laedt, da] of [[karteLaedt.x, karteDa.x], [karteLaedt.y, karteDa.y], [karteLaedt.width, karteDa.width], [kopfLaedt.height, kopfDa.height]]) {
        expect(Math.abs(laedt - da)).toBeLessThanOrEqual(1);
    }
});

test('Ruht der Zeiger auf der Zeile, ist die Mail beim Klick schon da: kein Platzhalter, kein zweiter Abruf', async ({ page }) => {
    const stub = await oeffneCenter(page, [mail(701, 'Winteraktion', newsletter), mail(702, 'Neue Öffnungszeiten', newsletter)]);
    await page.evaluate(() => {
        const w = window as unknown as { zzPlatzhalter: number };
        w.zzPlatzhalter = 0;
        new MutationObserver(() => { if (document.querySelector('[data-testid="verlauf-laedt"]')) w.zzPlatzhalter += 1; })
            .observe(document.body, { childList: true, subtree: true });
    });
    const geladen = page.waitForResponse('**/api/emails/701/thread');
    await zeile(page, 'Winteraktion').hover();
    await (await geladen).finished();
    await zeile(page, 'Winteraktion').click();
    await expect(imRahmen(page).getByText(LETZTER_ABSATZ)).toBeVisible();
    expect(await page.evaluate(() => (window as unknown as { zzPlatzhalter: number }).zzPlatzhalter)).toBe(0);
    expect(stub.verlaufAbrufe.filter(id => id === 701)).toHaveLength(1);
});

test('Mails mit height:100% und 100vh bekommen eine feste Höhe statt sich hochzuschaukeln', async ({ page }) => {
    const html = '<html><head><style>html,body{height:100%}.voll{min-height:100vh}</style></head><body><div class="voll"><p>Hallo Max</p></div>'
        + '<table height="100%"><tr><td>Zweiter Teil</td></tr></table></body></html>';
    await oeffneCenter(page, [mail(701, 'Winteraktion', html)]);
    await zeile(page, 'Winteraktion').click();
    await expect(imRahmen(page).getByText('Hallo Max')).toBeVisible();
    const hoehen = await rahmen(page).evaluate(async (el: HTMLIFrameElement) => {
        const werte: number[] = [];
        for (let i = 0; i < 30; i++) {
            await new Promise(weiter => requestAnimationFrame(weiter));
            werte.push(el.clientHeight);
        }
        return werte;
    });
    expect(new Set(hoehen).size).toBe(1);
    expect(hoehen[0]).toBeLessThan(400);
});

test('Eine bösartige Mail führt nichts aus und leitet die Seite nicht um', async ({ page, context }) => {
    // Jeder Schadcode meldet sich mit einer Anfrage an /zz-boese/… und setzt ein Kennzeichen, egal in welchem Fenster er läuft.
    const boese = (woher: string) => `try{top.zzBoese='${woher}'}catch(e){};try{parent.zzBoese='${woher}'}catch(e){};fetch('/zz-boese/${woher}')`;
    const angriffe: string[] = [];
    context.on('request', anfrage => { if (anfrage.url().includes('/zz-boese/')) angriffe.push(anfrage.url()); });
    const html = `<html><head><meta http-equiv="refresh" content="0;url=/zz-boese/meta"></head><body onload="${boese('body')}">
        <script>${boese('script')}</script>
        <img src="/zz-newsletter/kaputt.png" onerror="${boese('onerror')}">
        <img src="data:image/png;base64,kaputt" onerror="${boese('onerror-data')}">
        <svg onload="${boese('svg')}"><script>${boese('svg-script')}</script></svg>
        <iframe srcdoc="<script>top.zzBoese='srcdoc'</script>"></iframe>
        <object data="javascript:${boese('object')}"></object>
        <form action="/zz-boese/formular" target="_top"><button>Formular</button></form>
        <p><a href="javascript:${boese('link')}">Skript-Link</a></p>
        <p><a href="javascript:${boese('link-selbst')}" target="_self">Skript-Link selbst</a></p>
        <p><a href="/zz-umleitung/oben" target="_top">Umleitung oben</a></p>
        <p><a href="/zz-umleitung/eltern" target="_parent">Umleitung Eltern</a></p>
        <p onclick="${boese('onclick')}">Klick mich</p><p>Ende der Mail</p></body></html>`;
    const stub = await oeffneCenter(page, [mail(701, 'Winteraktion', html)]);
    await zeile(page, 'Winteraktion').click();
    await expect(imRahmen(page).getByText('Ende der Mail')).toBeVisible();
    await expect(rahmen(page)).toHaveAttribute('sandbox', 'allow-same-origin allow-popups allow-popups-to-escape-sandbox');
    await Promise.all(stub.haengendeBilder.map(route => route.abort()));
    const adresse = page.url();

    for (const name of ['Klick mich', 'Formular', 'Skript-Link', 'Skript-Link selbst', 'Umleitung oben', 'Umleitung Eltern']) {
        await imRahmen(page).getByText(name, { exact: true }).click();
    }
    // Genug Zeit für meta refresh (0 s), onerror und neue Fenster.
    await page.waitForTimeout(500);

    expect(angriffe).toEqual([]);
    // target="_top" darf höchstens einen neuen Tab öffnen (Safari), nie das ERP selbst umleiten.
    expect(page.url()).toBe(adresse);
    await expect(imRahmen(page).getByText('Ende der Mail')).toBeVisible();
    for (const fenster of context.pages()) {
        expect(await fenster.evaluate(() => (window as unknown as { zzBoese?: string }).zzBoese)).toBeUndefined();
    }
    expect(await rahmen(page).evaluate((el: HTMLIFrameElement) => (el.contentWindow as unknown as { zzBoese?: string }).zzBoese)).toBeUndefined();
});
