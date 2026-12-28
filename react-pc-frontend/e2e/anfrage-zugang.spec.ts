import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { json } from './hilfen/projektStub';
import { ANFRAGE_ID, KUNDEN_EMAIL_LANG, stubAnfrageApi } from './hilfen/anfrageStub';

/**
 * Zugang zu einer Anfrage freigeben (Kopf der Anfrage-Detailseite): freigeben, Stand mit Datum, entziehen.
 * Das Wort „Demo“ kommt aus der Antwort des Servers. Nur Dummy-Daten (DSGVO).
 */

const MAX = 'max@example.com';
const frei = (email: string, gueltigBis = '2027-01-27') => ({ email, frei: true, gueltigBis, mailGeplantUm: null as string | null });
const gesperrt = (email: string) => ({ email, frei: false, gueltigBis: null, mailGeplantUm: null });
const antwort = (teil: Record<string, unknown> = {}) =>
    ({ sichtbar: true, bezeichnung: 'Demo', stoerung: null, zugaenge: [gesperrt(MAX)], mailVerschickt: null, ...teil });

/**
 * Anfrage öffnen; der Zugang antwortet mit `start`, Freigeben und Entziehen ändern den Stand und hängen eine Notiz an.
 * Mit `mailGeplantUm` geht die Mail nicht sofort raus, sondern wartet bis `verschickeMail()`.
 */
async function oeffne(page: Page, start = antwort(), tab = 'geschaeftsdokumente', mailGeplantUm: string | null = null) {
    const notizen: Record<string, unknown>[] = [];
    const postfach = { abfragen: 0 };
    const detail = { abfragen: 0 };
    await stubAnfrageApi(page, { notizen });
    await page.route(`**/api/emails/reiter/anfrage/${ANFRAGE_ID}?**`, (route) => {
        postfach.abfragen += 1;
        return json(route, { eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 });
    });
    page.on('request', (anfrage) => {
        if (new URL(anfrage.url()).pathname === `/api/anfragen/${ANFRAGE_ID}`) detail.abfragen += 1;
    });
    let stand = start;
    const merke = (text: string) => notizen.unshift({
        id: notizen.length + 1, notiz: text, erstelltAm: '2026-12-28T10:00:00', mitarbeiterVorname: 'Anna', mitarbeiterNachname: 'Büro',
        mobileSichtbar: true, nurFuerErsteller: false, canEdit: false, bilder: [],
    });
    await page.route(`**/api/anfragen/${ANFRAGE_ID}/zugang**`, (route) => {
        if (route.request().method() === 'GET') return json(route, stand);
        const { email } = route.request().postDataJSON() as { email: string };
        const entziehen = route.request().url().endsWith('/entziehen');
        stand = antwort({ zugaenge: [entziehen ? gesperrt(email) : { ...frei(email), mailGeplantUm }] });
        merke(entziehen ? `Demo entzogen für ${email}.` : `Demo freigegeben für ${email} bis 27.01.2027.`);
        return json(route, { ...stand, mailVerschickt: entziehen || mailGeplantUm ? null : true });
    });
    await page.goto(`/anfragen?anfrageId=${ANFRAGE_ID}&tab=${tab}`);
    await expect(page.getByRole('button', { name: 'Bearbeiten' })).toBeVisible();
    const verschickeMail = () => { stand = antwort({ zugaenge: [frei(MAX)] }); merke(`Mail an ${MAX} verschickt.`); };
    return { postfach, detail, verschickeMail };
}

test.describe('Anfrage: Zugang freigeben', () => {
    test('freigeben, Stand mit Datum im Kopf, wieder entziehen', async ({ page }, testInfo) => {
        const { postfach, detail } = await oeffne(page, antwort(), 'emails');
        const knopf = page.getByRole('button', { name: 'Demo freigeben', exact: true });
        await expect(knopf).toBeEnabled();
        await expect.poll(() => postfach.abfragen).toBe(1);
        // Der vierte Knopf rutscht lieber unter den Titel, als ihn so schmal zu drücken, dass Wörter zerreißen.
        const titel = await page.getByRole('heading', { level: 1 }).boundingBox();
        expect(titel!.width, 'der Titel behält auf 14 Zoll genug Breite').toBeGreaterThan(220);
        await designPruefung(page, testInfo, 'anfrage-zugang-knopf', { primaerAktion: knopf });

        await knopf.click();
        const dialog = page.getByRole('dialog', { name: 'Demo freigeben' });
        await expect(dialog.getByText(MAX)).toBeVisible();
        const bestaetigen = dialog.getByRole('button', { name: 'Demo freigeben' });
        await designPruefung(page, testInfo, 'anfrage-zugang-dialog', { primaerAktion: bestaetigen });

        await bestaetigen.click();
        await expect(dialog).toBeHidden();
        await expect(page.getByText('Demo frei bis 27.01.2027')).toBeVisible();
        await expect(page.getByText(`Demo für ${MAX} freigegeben bis 27.01.2027. Die Mail ist raus.`)).toBeVisible();
        await expect(page.getByRole('button', { name: 'Tagebuch (1)' }), 'die Notiz ist ohne Neuladen da').toBeVisible();
        await expect.poll(() => postfach.abfragen, 'der Mailverlauf wurde neu geladen').toBeGreaterThan(1);
        await page.getByRole('button', { name: 'Meldung schließen' }).click();
        const entziehen = page.getByRole('button', { name: `Entziehen für ${MAX}` });
        await designPruefung(page, testInfo, 'anfrage-zugang-schild', { primaerAktion: entziehen });

        const vorEntziehen = detail.abfragen;
        await entziehen.click();
        const rueckfrage = page.getByRole('dialog', { name: 'Demo entziehen?' });
        await designPruefung(page, testInfo, 'anfrage-zugang-entziehen');
        await rueckfrage.getByRole('button', { name: 'Demo entziehen' }).click();
        await expect(page.getByText('Demo frei bis 27.01.2027')).toBeHidden();
        await expect(knopf).toBeEnabled();
        await expect(page.getByRole('button', { name: 'Tagebuch (2)' })).toBeVisible();
        await expect.poll(() => detail.abfragen, 'die Anfrage selbst wurde neu geladen').toBeGreaterThan(vorEntziehen);
    });

    test('Mail wartet: Uhrzeit steht da, danach erscheint sie von selbst und stört das Bearbeiten nicht', async ({ page }, testInfo) => {
        await page.clock.install({ time: new Date(2026, 11, 28, 19, 30) });
        const { postfach, verschickeMail } = await oeffne(page, antwort(), 'emails', new Date(2026, 11, 28, 19, 35).toISOString());
        await page.getByRole('button', { name: 'Demo freigeben', exact: true }).click();
        await page.getByRole('dialog').getByRole('button', { name: 'Demo freigeben' }).click();
        await expect(page.getByText(`Demo für ${MAX} freigegeben bis 27.01.2027. Die Mail geht um 19:35 Uhr raus.`)).toBeVisible();
        const hinweis = page.getByText('Mail geht um 19:35 Uhr raus', { exact: true });
        await expect(hinweis).toBeVisible();
        await expect(page.getByRole('button', { name: 'Tagebuch (1)' })).toBeVisible();
        await page.getByRole('button', { name: 'Meldung schließen' }).click();
        await designPruefung(page, testInfo, 'anfrage-zugang-mail-wartet', { primaerAktion: page.getByRole('button', { name: `Entziehen für ${MAX}` }) });

        await page.getByRole('button', { name: 'Bearbeiten' }).click();
        const titel = page.getByPlaceholder('Beschreibung des Bauvorhabens');
        await titel.fill('Vordach Mustermann');
        const vorher = postfach.abfragen;
        verschickeMail();
        await page.clock.fastForward('07:00');
        await expect(hinweis).toBeHidden();
        await expect.poll(() => postfach.abfragen, 'der Mailverlauf wurde still neu geladen').toBeGreaterThan(vorher);
        await expect(titel, 'die angefangene Änderung bleibt stehen').toHaveValue('Vordach Mustermann');
        await page.getByRole('button', { name: 'Abbrechen' }).click();
        await expect(page.getByRole('button', { name: 'Tagebuch (2)' })).toBeVisible();
    });

    test('mehrere Adressen, eine davon sehr lang: jede einzeln bedienbar, Info-Knopf lesbar', async ({ page }, testInfo) => {
        await oeffne(page, antwort({ zugaenge: [frei(MAX), { ...frei(KUNDEN_EMAIL_LANG, '2027-02-01'), mailGeplantUm: '2027-01-01T18:35:00Z' }, gesperrt('erika@example.com')] }));
        await expect(page.getByRole('button', { name: `Verlängern für ${KUNDEN_EMAIL_LANG}` })).toBeVisible();
        await expect(page.getByRole('button', { name: `Entziehen für ${MAX}` })).toBeVisible();
        await expect(page.getByRole('button', { name: 'Weitere Adresse freigeben' })).toBeVisible();
        await designPruefung(page, testInfo, 'anfrage-zugang-mehrere');

        await page.getByRole('button', { name: 'Mehr zu: Demo freigeben' }).click();
        await expect(page.getByRole('dialog', { name: 'Demo freigeben' })).toBeInViewport({ ratio: 1 });
        await infoScreenshot(page, testInfo);
    });

    test('Dienst gestört: Grund steht sichtbar da, Erneut versuchen gibt den Knopf frei', async ({ page }, testInfo) => {
        await oeffne(page);
        let gestoert = true;
        await page.route(`**/api/anfragen/${ANFRAGE_ID}/zugang`, (route) => json(route,
            gestoert ? antwort({ stoerung: 'Die Freigabe ist gerade nicht erreichbar.' }) : antwort()));
        await page.reload();
        const knopf = page.getByRole('button', { name: 'Demo freigeben', exact: true });
        await expect(knopf).toBeDisabled();
        await expect(page.getByText('Die Freigabe ist gerade nicht erreichbar.')).toBeVisible();
        await designPruefung(page, testInfo, 'anfrage-zugang-stoerung', { primaerAktion: page.getByRole('button', { name: 'Erneut versuchen' }) });

        gestoert = false;
        await page.getByRole('button', { name: 'Erneut versuchen' }).click();
        await expect(knopf).toBeEnabled();
        await expect(page.getByText('Die Freigabe ist gerade nicht erreichbar.')).toBeHidden();
    });
});

/** Das Info-Popover liegt gewollt über der Seite, daher nur der Screenshot ohne Überschneidungs-Prüfung. */
async function infoScreenshot(page: Page, testInfo: Parameters<typeof designPruefung>[1]) {
    await page.screenshot({ path: `${testInfo.project.outputDir}/design/anfrage-zugang-info--${testInfo.project.name}.png` });
}
