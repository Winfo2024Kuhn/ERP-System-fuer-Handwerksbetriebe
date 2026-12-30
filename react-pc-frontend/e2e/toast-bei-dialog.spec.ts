import type { Locator, Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeDokumentZuordnung, stubbeOffeneArtikelnummern } from './hilfen/api';
import { designPruefung } from './hilfen/design';

/** Floating top-right notifications must not move application or dialog layouts. */

const LIEFERANT_ID = 7;
const DOKUMENT_ID = 42;

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const DUMMY_DOKUMENT = {
    id: DOKUMENT_ID,
    typ: 'RECHNUNG',
    originalDateiname: 'rechnung-dummy.pdf',
    uploadDatum: '2026-08-01T10:00:00',
    geschaeftsdaten: {
        dokumentNummer: 'RE-2026-100',
        dokumentDatum: '2026-08-01',
        betragNetto: 100,
        betragBrutto: 119,
        mwstSatz: 0.19,
    },
    projektAnteile: [],
    verknuepfteDokumente: [],
};

const DUMMY_LIEFERANT = {
    id: LIEFERANT_ID,
    lieferantenname: 'Musterbedarf Baustoffe GmbH',
    lieferantenTyp: 'Lieferant',
    rollen: [],
    strasse: 'Musterweg 1',
    plz: '12345',
    ort: 'Musterstadt',
    emailAnzahl: 0,
    notizen: [],
    kundenEmails: [],
    dokumente: [DUMMY_DOKUMENT],
};

const MINI_PDF = Buffer.from(
    '%PDF-1.4\n1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n' +
    '3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>>endobj\ntrailer<</Size 4/Root 1 0 R>>\n%%EOF',
);

type AcquireVerhalten = 'frei' | 'fehler';

function lockDto(overrides: Partial<{ status: 'ACQUIRED' | 'LOCKED_BY_OTHER'; holderDisplayName: string; acquiredAt: string }> = {}) {
    return {
        status: 'ACQUIRED' as const,
        holderUserId: 1,
        holderDisplayName: 'Anna Büro',
        acquiredAt: new Date().toISOString(),
        lastHeartbeatAt: new Date().toISOString(),
        ...overrides,
    };
}

/** Stubbt alle /api-Routen, die das Oeffnen von LieferantDokumentModal ueber /lieferanten anfasst -- Stil aus e2e/lieferant-dokument-modal.spec.ts uebernommen. */
async function stubbeLieferantApi(page: Page, acquireVerhalten: AcquireVerhalten) {
    await page.route('**/api/auth/me', route => json(route, {
        id: 1, username: 'anna.buero', displayName: 'Anna Büro',
        active: true, roles: ['USER'], admin: false, requiresInitialSetup: false,
    }));

    await page.route('**/api/lieferanten**', route => {
        const pfad = new URL(route.request().url()).pathname;
        if (/\/dokumente\/\d+\/download$/.test(pfad)) {
            return route.fulfill({ status: 200, contentType: 'application/pdf', body: MINI_PDF });
        }
        if (/^\/api\/lieferanten\/\d+$/.test(pfad)) {
            return json(route, DUMMY_LIEFERANT);
        }
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}/statistik`) {
            return json(route, { bestellungAnzahl: 1, artikelAnzahl: 0, gesamtKosten: 100 });
        }
        if (pfad === `/api/lieferanten/${LIEFERANT_ID}/notizen`) {
            return json(route, []);
        }
        if (pfad === `/api/emails/reiter/lieferant/${LIEFERANT_ID}`) {
            return json(route, { eintraege: [], gesamt: 0, seite: 0, seitenGroesse: 25 });
        }
        if (pfad === '/api/lieferanten') {
            return json(route, { lieferanten: [], gesamt: 0 });
        }
        // Die Detailseite lädt diese Daten auch im Dokumente-Reiter nach.
        // Nur der jeweilige Test darf hier eine Fehlermeldung auslösen.
        if (route.request().method() === 'GET') {
            if (pfad === `/api/lieferanten/${LIEFERANT_ID}/statistik`) {
                return json(route, { bestellungAnzahl: 0, artikelAnzahl: 0, gesamtKosten: 0 });
            }
            if (pfad === `/api/lieferanten/${LIEFERANT_ID}/notizen`) {
                return json(route, []);
            }
        }
        return route.fulfill({ status: 404, body: '' });
    });

    await stubbeDokumentZuordnung(page, DOKUMENT_ID);
    await page.route(`**/api/datensatz-locks/EINGANG/${DOKUMENT_ID}/acquire`, route => {
        if (acquireVerhalten === 'frei') return json(route, lockDto());
        return route.fulfill({ status: 500, body: '' });
    });
    await page.route(`**/api/datensatz-locks/EINGANG/${DOKUMENT_ID}/heartbeat`, route => json(route, lockDto()));
    await page.route(`**/api/datensatz-locks/EINGANG/${DOKUMENT_ID}`, route => {
        if (route.request().method() === 'DELETE') return route.fulfill({ status: 204, body: '' });
        return route.fulfill({ status: 404, body: '' });
    });
}

function dialog(page: Page) {
    return page.getByRole('dialog', { name: 'Dokument bearbeiten' });
}

async function oeffneDokumentModal(page: Page) {
    await stubbeOffeneArtikelnummern(page);
    await page.goto(`/lieferanten?lieferantId=${LIEFERANT_ID}&tab=dokumente`);
    // Verankert: "Rechnung RE-2026-100 zu Kette zuordnen" nennt die Nummer ebenfalls.
    await page.getByRole('button', { name: /^RE-2026-100/ }).click();
    await expect(dialog(page)).toBeVisible();
}

/** Klickbarkeitspruefung fuer einen sichtbar beschrifteten Knopf (z.B. "Vorschau aktiv") -- per Textinhalt. */
async function erwarteTrefferPerText(page: Page, knopf: Locator, beschriftung: string) {
    const box = await knopf.boundingBox();
    if (!box) throw new Error(`Kein Bounding-Box fuer "${beschriftung}" gefunden`);
    const mitteX = box.x + box.width / 2;
    const mitteY = box.y + box.height / 2;

    const text = await page.evaluate(
        ({ x, y }) => document.elementFromPoint(x, y)?.closest('button')?.textContent ?? null,
        { x: mitteX, y: mitteY },
    );
    expect(
        text?.includes(beschriftung) ?? false,
        `elementFromPoint in der Mitte von "${beschriftung}" (${mitteX}, ${mitteY}) trifft einen anderen/keinen Knopf (Inhalt: "${text}") -- vermutlich verdeckt der Toast die Fussleiste/den Kopf`,
    ).toBe(true);
}

/** Klickbarkeitspruefung fuer einen Icon-only-Knopf (z.B. das Schliessen-X) -- per aria-label statt Textinhalt. */
async function erwarteTrefferPerAriaLabel(page: Page, knopf: Locator, ariaLabel: string) {
    const box = await knopf.boundingBox();
    if (!box) throw new Error(`Kein Bounding-Box fuer aria-label="${ariaLabel}" gefunden`);
    const mitteX = box.x + box.width / 2;
    const mitteY = box.y + box.height / 2;

    const treffer = await page.evaluate(
        ({ x, y }) => document.elementFromPoint(x, y)?.closest('button')?.getAttribute('aria-label') ?? null,
        { x: mitteX, y: mitteY },
    );
    expect(
        treffer,
        `elementFromPoint in der Mitte von aria-label="${ariaLabel}" (${mitteX}, ${mitteY}) trifft einen anderen Knopf (aria-label="${treffer}") -- vermutlich verdeckt der Toast das Element`,
    ).toBe(ariaLabel);
}

/**
 * Ueberlappungspruefung per Bounding-Box-Vergleich fuer nicht-interaktive
 * Elemente (Modal-Titel, Eyebrow) -- ein elementFromPoint-Test am
 * Box-MITTELPUNKT (wie bei den Knoepfen unten) haette den urspruenglichen
 * Befund NICHT zuverlaessig erkannt: die vom Design-Reviewer gemessene 12px-
 * Ueberlappung [Toast endet bei y=90, Titel beginnt bei y=78] traf nur den
 * OBEREN Rand des 28px hohen Titel-Elements -- dessen geometrische Mitte
 * (y=92) liegt bereits UNTERHALB des Toast-Endes und wuerde von
 * elementFromPoint gar nicht mehr getroffen, obwohl sich die beiden
 * Rechtecke nachweislich ueberschneiden. Diese Pruefung vergleicht darum
 * direkt die beiden Rechtecke -- dieselbe Methode, mit der der Befund
 * gemessen wurde.
 */
async function erwarteKeineUeberlappungMitToast(toast: Locator, ziel: Locator, beschreibung: string) {
    const toastBox = await toast.boundingBox();
    const zielBox = await ziel.boundingBox();
    if (!toastBox) throw new Error('Kein Bounding-Box fuer den Toast-Container gefunden');
    if (!zielBox) throw new Error(`Kein Bounding-Box fuer "${beschreibung}" gefunden`);

    const ueberlappt =
        toastBox.x < zielBox.x + zielBox.width && toastBox.x + toastBox.width > zielBox.x &&
        toastBox.y < zielBox.y + zielBox.height && toastBox.y + toastBox.height > zielBox.y;

    expect(
        ueberlappt,
        `Toast [${toastBox.x},${toastBox.y},${toastBox.width},${toastBox.height}] ueberlappt "${beschreibung}" ` +
        `[${zielBox.x},${zielBox.y},${zielBox.width},${zielBox.height}]`,
    ).toBe(false);
}

async function erwarteSchwebendeMeldung(page: Page, toast: Locator) {
    await expect(toast).toBeVisible();
    const box = await toast.boundingBox();
    if (!box) throw new Error('Keine Meldung sichtbar');
    const viewport = page.viewportSize()!;
    expect(box.y).toBe(16);
    expect(viewport.width - box.x - box.width).toBe(16);
    expect(box.width).toBeLessThanOrEqual(384);
    expect(box.height).toBeLessThanOrEqual(Math.min(viewport.height / 4, 192));
    expect(await toast.evaluate(element => getComputedStyle(element).position)).toBe('fixed');
    expect(await toast.evaluate(element => getComputedStyle(element).pointerEvents)).toBe('none');
    expect(await page.evaluate(() => document.documentElement.style.getPropertyValue('--pc-toast-height'))).toBe('');
}

/**
 * Prueft, dass der Toast ueber ALLEM anderen liegt -- insbesondere ueber
 * einem gleichzeitig offenen Confirm-Backdrop (Task 8c Nachtrag,
 * Code-Review-Befund 4). `elementFromPoint` in der Toast-Mitte muss ein
 * Element INNERHALB des Toast-Containers treffen; trifft es stattdessen den
 * Confirm-Backdrop, wuerde ein Klick auf den (optisch sichtbaren) Toast in
 * Wirklichkeit `handleCancel` des Confirm-Dialogs ausloesen.
 */
async function erwarteToastLiegtUeberAllem(page: Page, toast: Locator) {
    const box = await toast.boundingBox();
    if (!box) throw new Error('Kein Bounding-Box fuer den Toast-Container gefunden');
    const mitteX = box.x + box.width / 2;
    const mitteY = box.y + box.height / 2;
    const toastHandle = await toast.elementHandle();
    if (!toastHandle) throw new Error('Kein Element-Handle fuer den Toast-Container gefunden');

    const ergebnis = await page.evaluate(
        ([toastEl, x, y]) => {
            const treffer = document.elementFromPoint(x, y);
            return {
                liegtImToast: !!treffer && (treffer === toastEl || (toastEl as Element).contains(treffer)),
                trefferTag: treffer?.tagName ?? null,
                trefferKlasse: (treffer as HTMLElement | null)?.className ?? null,
            };
        },
        [toastHandle, mitteX, mitteY] as const,
    );
    expect(
        ergebnis.liegtImToast,
        `elementFromPoint in der Mitte des Toasts (${mitteX}, ${mitteY}) trifft nicht den Toast, sondern ` +
        `<${ergebnis.trefferTag} class="${ergebnis.trefferKlasse}"> -- vermutlich liegt der Confirm-Backdrop darueber`,
    ).toBe(true);
}

test.describe('Schwebende Meldungen bei offenem Dialog', () => {
    test('Fehler-Toast schwebt oben rechts, lässt die Fußleiste frei und kann ohne Dialogverlust geschlossen werden', async ({ page }, testInfo) => {
        await stubbeLieferantApi(page, 'fehler');
        await oeffneDokumentModal(page);

        // Der Sperr-Abruf schlaegt fehl (500) -- LieferantDokumentModal loest
        // automatisch toast.error(LOCK_FEHLER_TEXT) aus (echter Ablauf, siehe
        // LieferantDokumentModal.tsx).
        const toastContainer = page.getByTestId('toast-container');
        await expect(toastContainer).toContainText('Sperre konnte nicht geholt werden');

        await erwarteSchwebendeMeldung(page, toastContainer);
        const dialogVorher = await dialog(page).boundingBox();
        const mainVorher = await page.locator('main').boundingBox();
        await page.evaluate(() => {
            const absatz = document.querySelector('[data-testid="toast-container"] p');
            if (absatz) absatz.textContent = 'Sperre konnte nicht geholt werden. Bitte versuchen Sie es später erneut.';
        });

        const toastAbsatz = toastContainer.locator('p');
        const zeilenhoehe = await toastAbsatz.evaluate(el => el.getBoundingClientRect().height);
        // Eine Zeile bei text-sm/leading-5 ist 20px hoch -- ab 2 Zeilen sind
        // es mindestens 40px. Schlaegt diese Zusicherung fehl, ist der Text
        // oben zu kurz/lang fuer eine zuverlaessig zweizeilige Probe.
        expect(zeilenhoehe, 'Der injizierte Text sollte auf genau zwei Zeilen umbrechen').toBeGreaterThanOrEqual(36);
        expect(zeilenhoehe).toBeLessThanOrEqual(80);

        const schliessenKnopf = dialog(page).getByRole('button', { name: 'Schließen' });
        const vorschauKnopf = dialog(page).getByRole('button', { name: /Vorschau/ });
        const titel = dialog(page).getByRole('heading', { name: 'Dokument bearbeiten', level: 2 });
        const eyebrow = dialog(page).getByText('PDF-Vorschau', { exact: true });
        const abbrechenKnopf = dialog(page).getByRole('button', { name: 'Abbrechen' });
        const speichernKnopf = dialog(page).getByRole('button', { name: 'Speichern' });

        await page.screenshot({ path: testInfo.outputPath('toast-bei-dialog-schwebend.png'), animations: 'disabled' });
        expect(await dialog(page).boundingBox()).toEqual(dialogVorher);
        expect(await page.locator('main').boundingBox()).toEqual(mainVorher);
        await erwarteKeineUeberlappungMitToast(toastContainer, titel, 'Dokument bearbeiten (Modal-Titel)');
        await erwarteKeineUeberlappungMitToast(toastContainer, eyebrow, 'PDF-Vorschau (Eyebrow)');
        await erwarteTrefferPerText(page, abbrechenKnopf, 'Abbrechen');
        await erwarteTrefferPerText(page, speichernKnopf, 'Speichern');
        await toastContainer.getByRole('button', { name: 'Meldung schließen' }).click();
        await expect(toastContainer).toBeHidden();
        expect(await dialog(page).boundingBox()).toEqual(dialogVorher);
        expect(await page.locator('main').boundingBox()).toEqual(mainVorher);
        await erwarteTrefferPerAriaLabel(page, schliessenKnopf, 'Schließen');
        await erwarteTrefferPerText(page, vorschauKnopf, 'Vorschau');
        await erwarteTrefferPerText(page, abbrechenKnopf, 'Abbrechen');
        await erwarteTrefferPerText(page, speichernKnopf, 'Speichern');
    });

    test('Versionskonflikt bleibt ein eigener Dialog ohne reservierten Meldungsplatz', async ({ page }, testInfo) => {
        await stubbeLieferantApi(page, 'frei');
        await page.route(`**/api/lieferant-dokumente/${DOKUMENT_ID}`, route => {
            if (route.request().method() !== 'PUT') return route.fulfill({ status: 404, body: '' });
            return json(
                route,
                {
                    message:
                        'Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden.',
                },
                409,
            );
        });
        await oeffneDokumentModal(page);

        await dialog(page).getByRole('button', { name: 'Speichern' }).click();

        // Task 8a, Punkt 3: role="dialog"/aria-modal auf dem Confirm selbst --
        // vorher unauffindbar per getByRole('dialog', ...), und der globale
        // Toast-Umzug erkannte diesen Dialog gar nicht als "offen".
        const konfliktDialog = page.getByRole('dialog', { name: 'Nicht gespeichert' });
        await expect(konfliktDialog).toBeVisible();
        await expect(konfliktDialog).toHaveAttribute('aria-modal', 'true');

        // Der 409 oeffnet nur den Confirm-Dialog, er loest keine Meldung aus.
        // Dann darf die Meldungsflaeche auch keinen Platz kosten: leer heisst
        // --pc-toast-height = 0, sonst schoebe eine unsichtbare Flaeche die
        // ganze Anwendung nach unten.
        const toastContainer = page.getByTestId('toast-container');
        await expect(toastContainer).toBeHidden();
        const reservierteHoehe = await page.evaluate(() =>
            parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--pc-toast-height')) || 0);
        expect(reservierteHoehe, 'Ohne Meldung darf die Meldungsflaeche keinen Platz belegen').toBe(0);

        await designPruefung(page, testInfo, 'toast-bei-dialog-versionskonflikt', {
            primaerAktion: konfliktDialog.getByRole('button', { name: 'Neu laden' }),
        });

        await konfliktDialog.getByRole('button', { name: 'Abbrechen' }).click();
        await expect(konfliktDialog).not.toBeVisible();
    });

    test('Meldung bleibt neben offenem Confirm-Dialog lesbar und anklickbar, statt hinter dessen Backdrop zu verschwinden', async ({ page }, testInfo) => {
        // toast.tsx (z-[9999]) und confirm-dialog.tsx (Backdrop z-[10000],
        // Dialog z-[10001]) sind beide `fixed` im selben Stacking-Kontext --
        // der Confirm-Backdrop lag bisher UEBER dem Toast. Reproduziert mit
        // zwei echten, nacheinander ausgeloesten Speicherversuchen: der erste
        // schlaegt mit 500 fehl (echter Fehler-Toast, 5s Anzeigedauer), der
        // zweite (noch waehrend der Toast sichtbar ist) liefert 409 und
        // oeffnet den Confirm-Dialog "Nicht gespeichert" darueber.
        await stubbeLieferantApi(page, 'frei');
        let speicherVersuche = 0;
        await page.route(`**/api/lieferant-dokumente/${DOKUMENT_ID}`, route => {
            if (route.request().method() !== 'PUT') return route.fulfill({ status: 404, body: '' });
            speicherVersuche += 1;
            if (speicherVersuche === 1) {
                return route.fulfill({ status: 500, body: '' });
            }
            return json(
                route,
                {
                    message:
                        'Jemand anders hat diese Daten gerade gespeichert. Deine Änderungen wurden nicht übernommen — bitte neu laden.',
                },
                409,
            );
        });
        await oeffneDokumentModal(page);

        const speichernKnopf = dialog(page).getByRole('button', { name: 'Speichern' });
        await speichernKnopf.click();

        const toastContainer = page.getByTestId('toast-container');
        await expect(toastContainer).toContainText('Das Dokument konnte nicht gespeichert werden.');
        await erwarteSchwebendeMeldung(page, toastContainer);

        // Zweiter Versuch, noch waehrend der erste Toast sichtbar ist (5s-Timer
        // laeuft noch) -- der Confirm-Dialog oeffnet sich jetzt zusaetzlich.
        await speichernKnopf.click();
        const konfliktDialog = page.getByRole('dialog', { name: 'Nicht gespeichert' });
        await expect(konfliktDialog).toBeVisible();
        await expect(toastContainer).toContainText('Das Dokument konnte nicht gespeichert werden.');

        await page.screenshot({ path: testInfo.outputPath('toast-ueber-confirm-backdrop.png'), animations: 'disabled' });
        await expect(konfliktDialog.getByRole('button', { name: 'Neu laden' })).toBeInViewport();

        await erwarteToastLiegtUeberAllem(page, toastContainer);
    });

    test('bei kleiner Fensterhöhe bleiben acht Meldungen begrenzt und verändern den offenen Entwurf nicht', async ({ page }, testInfo) => {
        await page.setViewportSize({ width: page.viewportSize()!.width, height: 540 });
        await page.clock.install({ time: new Date('2026-10-09T09:00:00Z') });
        await stubbeLieferantApi(page, 'frei');
        await page.route(`**/api/lieferant-dokumente/${DOKUMENT_ID}`, route => route.fulfill({ status: 500, body: '' }));
        await oeffneDokumentModal(page);
        // Die acht Meldungen sollen gemeinsam geprüft werden. install() allein
        // lässt Timer weiterlaufen und ältere Toasts unter Last verschwinden.
        // Erst jetzt anhalten: Die Seite wird nachgeladen (React.lazy), und
        // Suspense zeigt sie erst nach einem kurzen Timer – bei angehaltener
        // Uhr bliebe sonst „Seite wird geladen …“ stehen.
        await page.clock.pauseAt(new Date('2026-10-09T09:01:00Z'));
        const feld = dialog(page).getByRole('textbox').first();
        await feld.fill('RE-2026-TEST');
        const vorher = await dialog(page).boundingBox();
        const mainVorher = await page.locator('main').boundingBox();
        const speichern = dialog(page).getByRole('button', { name: 'Speichern' });
        const meldungen = page.getByRole('region', { name: 'Meldungen' });
        for (let count = 1; count <= 8; count++) {
            await speichern.click();
            await expect(meldungen.getByRole('alert')).toHaveCount(count);
        }
        await erwarteSchwebendeMeldung(page, meldungen);
        expect(await dialog(page).boundingBox()).toEqual(vorher);
        expect(await page.locator('main').boundingBox()).toEqual(mainVorher);
        await expect(feld).toHaveValue('RE-2026-TEST');
        await erwarteTrefferPerText(page, speichern, 'Speichern');
        await page.screenshot({ path: testInfo.outputPath('toast-kleine-fensterhoehe.png'), animations: 'disabled' });
        const schliessen = meldungen.getByRole('button', { name: 'Meldung schließen' }).last();
        await schliessen.focus();
        await schliessen.press('Enter');
        await expect(meldungen.getByRole('alert')).toHaveCount(7);
        await expect(dialog(page)).toBeVisible();
        await page.clock.fastForward(5000);
        await expect(meldungen).toBeHidden();
        expect(await dialog(page).boundingBox()).toEqual(vorher);
        await expect(feld).toHaveValue('RE-2026-TEST');
    });
});
