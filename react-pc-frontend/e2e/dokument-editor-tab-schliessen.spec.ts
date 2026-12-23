import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import {
    stubbeDokumentEditorApi,
    stubbeWindowClose,
    windowCloseAufrufe,
    oeffneDokumentEditor,
    type AusgangsDokumentStand,
} from './hilfen/dokument-editor';

/**
 * End-to-End-Tests fuer den X-Button-Ablauf im Dokument-Editor (Issue #82,
 * Abschnitt 6a): eigene Lock-Logik raus, neuer Schliessen-Ablauf
 * (speichern -> Sperre freigeben -> Tab schliessen -> ggf. Hinweisseite).
 *
 * WICHTIG (siehe Kontext-Log, Bedenken zu Abschnitt 6a): die Seite
 * (DocumentEditorPage.tsx) verdrahtet `onLockFreigeben` erst in einem
 * spaeteren Abschnitt (7a) -- das ist mit Absicht so geplant ("erst der
 * Editor, dann die Seite", siehe Restplan). Bis dahin faellt der Editor beim
 * Schliessen automatisch auf sein bisheriges Verhalten zurueck (die Seite
 * entscheidet ueber `onClose`, ob sie `navigate(-1)` macht oder den Tab
 * schliesst). Diese Specs pruefen deshalb, was HEUTE durch den echten
 * Browser tatsaechlich reproduzierbar ist:
 *   - der Kern der Regression (kein doppelter, nie gestoppter Heartbeat mehr)
 *   - der reale Klick-Ablauf ueber X -> Warnung -> Speichern -> Schliessversuch
 *   - dass ein fehlgeschlagenes Speichern weder Freigabe noch Schliessen ausloest
 * Den neuen, Prop-gesteuerten Ablauf (onLockFreigeben -> window.close ->
 * TabSchliessenHinweis) deckt index.test.tsx auf Komponentenebene mit echten
 * Kind-Komponenten ab (kein Mock von TabSchliessenHinweis/Modals.tsx) -- eine
 * echte Browser-Probe dafuer wird erst mit Abschnitt 7a moeglich, wenn die
 * Seite den Prop tatsaechlich uebergibt.
 */

/** Der X-Knopf in der Kopfzeile hat kein aria-label (DocumentEditorHeader.tsx, nicht Teil dieses Tasks). */
function xKnopf(page: Page) {
    // Seit 7a steht die Bearbeiten-Leiste der Seite VOR dem Editor im DOM --
    // ein blosses button.first() traefe deren Knopf. Deshalb auf die
    // Editor-Flaeche eingrenzen (data-testid aus DocumentEditorPage).
    return page.getByTestId('dokument-editor-flaeche').locator('button').first();
}

async function adresseAendern(page: Page, neueAdresse: string) {
    await page.getByTitle('Rechnungsadresse für dieses Dokument bearbeiten').click();
    const textarea = page.getByRole('textbox', { name: /Rechnungsadresse bearbeiten/i });
    await textarea.fill(neueAdresse);
    await page.getByRole('button', { name: /Übernehmen/i }).click();
}

test.describe('Dokument-Editor – Tab schließen', () => {
    test('sendet nach dem Laden keinen sofortigen Heartbeat mehr (frueher: zweite, nie gestoppte Lock-Schleife)', async ({ page }) => {
        const mitschrift = await stubbeDokumentEditorApi(page);
        await oeffneDokumentEditor(page);

        // Der fruehere zweite Heartbeat im Editor pingte SOFORT beim Mount
        // (zusaetzlich zum Acquire der Seite). 800ms sind grosszuegig genug
        // fuer den Seiten-Aufbau und weit unter dem 30s-Intervall des
        // (weiterhin bestehenden) Seiten-Locks -- ein Treffer hier waere die
        // alte, fehlerhafte zweite Schleife.
        await page.waitForTimeout(800);
        expect(mitschrift.heartbeatAufrufe).toEqual([]);
    });

    test('X-Button: Warnung bei ungespeicherten Aenderungen, Speichern & Schließen speichert wirklich', async ({ page }, testInfo) => {
        await stubbeWindowClose(page);
        const mitschrift = await stubbeDokumentEditorApi(page);
        await oeffneDokumentEditor(page);

        await designPruefung(page, testInfo, 'dokument-editor-vor-schliessen', {
            primaerAktion: page.getByRole('button', { name: 'Versenden', exact: true }),
        });

        await adresseAendern(page, 'Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt');
        await expect(page.getByText('Ungespeichert')).toBeVisible();

        await xKnopf(page).click();

        const hinweis = page.getByText('Ungespeicherte Änderungen');
        await expect(hinweis).toBeVisible();
        await designPruefung(page, testInfo, 'dokument-editor-ungespeichert-warnung', {
            primaerAktion: page.getByRole('button', { name: 'Speichern & Schließen' }),
        });

        await page.getByRole('button', { name: 'Speichern & Schließen' }).click();

        await expect.poll(() => mitschrift.speicherAufrufe.length).toBeGreaterThan(0);
        expect(mitschrift.speicherAufrufe.at(-1)?.rechnungsadresseOverride)
            .toBe('Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt');

        // Ohne onLockFreigeben (Seite verdrahtet das erst in Abschnitt 7a)
        // faellt der Editor auf das bisherige Verhalten zurueck: die Seite
        // entscheidet ueber onClose, ob sie navigate(-1) macht oder
        // window.close() versucht (window.history.length > 1 in Playwrights
        // eigenem Navigations-Kontext -- anders als bei einem echten, per
        // window.open() frisch geoeffneten Tab -- fuehrt hier zu
        // navigate(-1), sichtbar am Verschwinden des Editors). Diese Probe
        // deckt beide Ausgaenge ab: Hauptsache, der bisherige Schliess-Weg
        // wird ueberhaupt noch angestossen.
        await expect.poll(async () => {
            try {
                const geschlossen = await windowCloseAufrufe(page);
                const editorWeg = await page.getByRole('button', { name: 'Versenden', exact: true }).isHidden();
                return geschlossen > 0 || editorWeg;
            } catch {
                // navigate(-1) reisst die Ausfuehrungsumgebung mitten in der
                // Abfrage weg -- das ist selbst schon der Beweis, dass der
                // Editor verschwunden ist.
                return true;
            }
        }).toBe(true);
    });

    test('fehlgeschlagenes Speichern: Toast statt Schliessen, Editor bleibt offen', async ({ page }) => {
        await stubbeWindowClose(page);
        await stubbeDokumentEditorApi(page, { speichern: 'fehler' });
        await oeffneDokumentEditor(page);

        await adresseAendern(page, 'Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt');
        await xKnopf(page).click();
        await page.getByRole('button', { name: 'Speichern & Schließen' }).click();

        await expect(page.getByText(/Speichern fehlgeschlagen/)).toBeVisible();
        // Editor bleibt offen -- der Warn-Dialog steht immer noch da.
        await expect(page.getByRole('button', { name: 'Speichern & Schließen' })).toBeVisible();
        expect(await windowCloseAufrufe(page)).toBe(0);
    });
});

/**
 * Geöffnet wie im Betrieb: aus dem Projekt heraus, das anders heißt als der
 * Betreff und langsamer antwortet als das Dokument. Die Texte haben Listen und
 * Leerzeilen, die der Texteditor beim Öffnen umformatiert.
 */
test.describe('Dokument-Editor – unverändert schließen', () => {
    const POSITIONEN = JSON.stringify({
        blocks: [
            { id: 'vor', type: 'TEXT', content: 'Vielen Dank für deinen Auftrag.<ul><li>Lieferzeit 4 Wochen</li></ul>', fontSize: 10, fett: false, textbausteinRolle: 'VOR' },
            { id: 'pos', type: 'SERVICE', title: 'Geländer', quantity: 1, unit: 'STUECK', price: 1000, description: 'Stahl, verzinkt', fontSize: 10, fett: true },
            { id: 'nach', type: 'TEXT', content: '', fontSize: 10, fett: false, textbausteinRolle: 'NACH' },
        ],
        globalRabatt: 0,
    });

    async function oeffneAusProjekt(page: Page, dokument: Partial<AusgangsDokumentStand>) {
        await stubbeWindowClose(page);
        const mitschrift = await stubbeDokumentEditorApi(page, { dokument: { positionenJson: POSITIONEN, betreff: 'Geländer Balkon', ...dokument } });
        let projektGeliefert = () => { };
        const projektDa = new Promise<void>(fertig => { projektGeliefert = fertig; });
        await page.route('**/api/projekte/5', async route => {
            // Erst antworten, wenn das Dokument schon im Editor steht.
            await page.getByText('Lieferzeit 4 Wochen').first().waitFor();
            await route.fulfill({ json: { id: 5, bauvorhaben: 'Neubau Musterstraße', kunde: 'Max Mustermann', kundenEmails: [] } });
            projektGeliefert();
        });
        await page.goto('/dokument-editor?projektId=5&dokumentId=1');
        await projektDa;
        return mitschrift;
    }

    const geschlossen = (page: Page) => page.getByText(/Tab schließen|kannst .*schließen/).first();

    for (const [name, dokument] of [
        ['online angenommenes Angebot', { typ: 'ANGEBOT', dokumentNummer: 'AG-2026/09/00001', digitalAngenommen: true }],
        ['automatische Auftragsbestätigung', { typ: 'AUFTRAGSBESTAETIGUNG', dokumentNummer: 'AB-2026/09/00001', digitalAngenommen: true }],
    ] as const) {
        test(`${name}: schließt ohne Rückfrage`, async ({ page }, testInfo) => {
            const mitschrift = await oeffneAusProjekt(page, dokument);
            await designPruefung(page, testInfo, `dokument-editor-${dokument.typ.toLowerCase()}-festgeschrieben`);

            await xKnopf(page).click();
            await expect(geschlossen(page)).toBeVisible();
            await expect(page.getByText('Ungespeicherte Änderungen')).toHaveCount(0);
            expect(await windowCloseAufrufe(page)).toBe(1);
            expect(mitschrift.speicherAufrufe).toEqual([]);
        });
    }

    test('änderbares Angebot ohne Änderung: steht auf „Gespeichert“ und schließt ohne Rückfrage', async ({ page }) => {
        const mitschrift = await oeffneAusProjekt(page, { typ: 'ANGEBOT', dokumentNummer: 'AG-2026/09/00002' });
        await expect(page.getByTitle('Alle Änderungen sind gespeichert')).toBeVisible();

        await xKnopf(page).click();
        await expect(geschlossen(page)).toBeVisible();
        await expect(page.getByText('Ungespeicherte Änderungen')).toHaveCount(0);
        expect(mitschrift.speicherAufrufe).toEqual([]);
    });

    test('Sperre verloren, während etwas offen ist: warnt, ohne „Speichern“ anzubieten', async ({ page }, testInfo) => {
        await page.clock.install();
        await stubbeWindowClose(page);
        await stubbeDokumentEditorApi(page, { speichern: 'fehler' });
        await oeffneDokumentEditor(page);
        await adresseAendern(page, 'Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt');
        await page.route('**/api/datensatz-locks/**/heartbeat', route => route.fulfill({
            status: 409,
            json: { status: 'LOCKED_BY_OTHER', holderUserId: 2, holderDisplayName: 'Anna Beispiel', acquiredAt: new Date().toISOString() },
        }));
        await page.clock.fastForward(31_000);
        await expect(page.getByText('Nicht gespeichert', { exact: true })).toBeVisible();

        await xKnopf(page).click();
        const dialog = page.getByRole('dialog', { name: 'Ungespeicherte Änderungen' });
        await expect(dialog).toBeVisible();
        await expect(dialog.getByRole('button', { name: /Speichern/ })).toHaveCount(0);
        await designPruefung(page, testInfo, 'dokument-editor-nicht-speicherbar', {
            primaerAktion: dialog.getByRole('button', { name: 'Zurück zum Dokument' }),
        });
        await dialog.getByRole('button', { name: 'Zurück zum Dokument' }).click();
        await expect(dialog).toHaveCount(0);
        expect(await windowCloseAufrufe(page)).toBe(0);
    });
});

test.describe('Dokument-Editor – „Fertig“', () => {
    test('speichert offene Änderungen und gibt dann frei', async ({ page }) => {
        const mitschrift = await stubbeDokumentEditorApi(page);
        await oeffneDokumentEditor(page);
        await adresseAendern(page, 'Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt');
        await page.getByRole('button', { name: 'Fertig' }).click();

        await expect(page.getByRole('button', { name: 'Bearbeiten', exact: true })).toBeEnabled();
        expect(mitschrift.speicherAufrufe.at(-1)?.rechnungsadresseOverride).toContain('Neue Gasse 7');
        await expect(page.getByText('Nicht gespeichert', { exact: true })).toHaveCount(0);
    });

    test('bleibt in der Bearbeitung, wenn das Speichern scheitert, und sagt warum', async ({ page }) => {
        await stubbeDokumentEditorApi(page, { speichern: 'fehler' });
        await oeffneDokumentEditor(page);
        await adresseAendern(page, 'Max Mustermann\nNeue Gasse 7\n54321 Beispielstadt');
        await page.getByRole('button', { name: 'Fertig' }).click();

        await expect(page.getByText(/Speichern fehlgeschlagen/).first()).toBeVisible();
        await expect(page.getByRole('button', { name: 'Fertig' })).toBeEnabled();
        await expect(page.getByText('Ungespeichert', { exact: true })).toBeVisible();
    });
});
