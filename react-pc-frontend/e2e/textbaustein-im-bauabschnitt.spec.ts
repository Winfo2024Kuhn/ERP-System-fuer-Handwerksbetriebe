import type { Locator, Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { stubbeDokumentEditorApi, oeffneDokumentEditor } from './hilfen/dokument-editor';

/**
 * End-to-End-Spec „Textbaustein im Bauabschnitt“ im Dokumenteditor:
 *  1. Textbaustein im Bauabschnitt bearbeiten → „In Stammdaten speichern“ →
 *     gespeicherten Textbaustein ändern (PUT).
 *  2. Textbaustein im Bauabschnitt per Ziehen über die Leistung verschieben.
 *  3. Textbaustein von der obersten Ebene in den zugeklappten Bauabschnitt
 *     ziehen, danach eine Leistung per Tastatur verschieben.
 *
 * /api ist vollständig gestubbt (kein Backend). DSGVO: nur Dummy-Daten.
 */

const STATIK = {
    id: 4,
    name: 'Hinweis Statik',
    typ: 'FREITEXT',
    beschreibung: null,
    html: '<p>Die Statik stellt der Bauherr.</p>',
    placeholders: [],
    dokumenttypen: ['Rechnung'],
    sortOrder: null,
};

const DOKUMENT_MIT_BAUABSCHNITT = JSON.stringify({
    blocks: [{
        id: 'abschnitt-1',
        type: 'SECTION_HEADER',
        sectionLabel: 'Rohbau',
        children: [
            { id: 'pos-1', type: 'SERVICE', title: 'Mauerwerk erstellen', quantity: 10, unit: 'm²', price: 50 },
            { id: 'text-1', type: 'TEXT', content: '<p>Die Statik stellt der Bauherr.</p>', textbausteinId: 4 },
        ],
    }],
    globalRabatt: 0,
});

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

/** Stubbt die Textbausteine; liefert die mitgeschriebenen PUT-Bodies. */
async function stubbeTextbausteine(page: Page): Promise<Record<string, unknown>[]> {
    const puts: Record<string, unknown>[] = [];
    await page.route('**/api/textbausteine', route => json(route, [STATIK]));
    await page.route('**/api/textbausteine/4', route => {
        if (route.request().method() !== 'PUT') return json(route, STATIK);
        const body = route.request().postDataJSON() as Record<string, unknown>;
        puts.push(body);
        return json(route, { ...STATIK, ...body, id: 4 });
    });
    await page.route('**/api/textbausteine/dokumenttyp-gruppen', route =>
        json(route, [{ gruppe: 'Rechnungen', dokumenttypen: ['Rechnung'] }]));
    return puts;
}

const MIT_TEXT_OBEN = JSON.stringify({
    ...JSON.parse(DOKUMENT_MIT_BAUABSCHNITT),
    blocks: [
        ...JSON.parse(DOKUMENT_MIT_BAUABSCHNITT).blocks,
        { id: 'text-oben', type: 'TEXT', content: '<p>Anfahrt nach Aufwand.</p>' },
    ],
});

async function oeffneMitBauabschnitt(page: Page, positionenJson = DOKUMENT_MIT_BAUABSCHNITT, aufklappen = true) {
    const mitschrift = await stubbeDokumentEditorApi(page, { dokument: { positionenJson } });
    const puts = await stubbeTextbausteine(page);
    await oeffneDokumentEditor(page);
    if (aufklappen) await page.getByRole('button', { name: 'Aufklappen' }).click();
    return { mitschrift, puts };
}

/**
 * Wartet in der Seite selbst, bis ein dnd-kit-Timer mit `ms` Verzögerung gelaufen ist. Ein später gestellter
 * setTimeout mit gleicher oder größerer Verzögerung läuft erst danach, auch wenn der Rechner ausgelastet ist.
 */
async function dndKitTimerAbwarten(page: Page, ms: number): Promise<void> {
    await page.evaluate(warten => new Promise<void>(fertig => { setTimeout(fertig, warten); }), ms);
}

/** Speichert und liefert die Karten-Ids im Bauabschnitt aus dem letzten Speichern. */
async function gespeicherteKinder(page: Page, mitschrift: Awaited<ReturnType<typeof stubbeDokumentEditorApi>>): Promise<string[]> {
    const vorher = mitschrift.speicherAufrufe.length;
    // dnd-kit schluckt nach dem Loslassen der Maus noch 50 ms lang jeden Klick (Abfang-Horcher, per setTimeout entfernt).
    await dndKitTimerAbwarten(page, 50);
    await page.getByRole('button', { name: /^Speichern/i }).click();
    await expect.poll(() => mitschrift.speicherAufrufe.length).toBeGreaterThan(vorher);
    const gespeichert = JSON.parse(String(mitschrift.speicherAufrufe.at(-1)?.positionenJson)) as {
        blocks: { id: string; children?: { id: string }[] }[];
    };
    return gespeichert.blocks.find(b => b.id === 'abschnitt-1')?.children?.map(c => c.id) ?? [];
}

const karte = (page: Page, id: string): Locator => page.locator(`[data-block-id="${id}"]`);

test.describe('Dokument-Editor – Textbaustein im Bauabschnitt', () => {
    test('Text im Bauabschnitt bearbeiten und den gespeicherten Textbaustein ändern', async ({ page }, testInfo) => {
        const { puts } = await oeffneMitBauabschnitt(page);

        const text = karte(page, 'text-1');
        const editor = text.locator('[contenteditable="true"]');
        await expect(editor).toContainText('Die Statik stellt der Bauherr.');
        await editor.click();
        await page.keyboard.press('End');
        await page.keyboard.type(' Prüfstatik nach Absprache.');
        await expect(editor).toContainText('Prüfstatik nach Absprache.');

        const knopf = text.getByRole('button', { name: 'In Stammdaten speichern' });
        await expect(knopf).toBeVisible();
        await designPruefung(page, testInfo, 'textbaustein-im-bauabschnitt-bearbeitet', { primaerAktion: knopf });
        await knopf.click();

        const dialog = page.getByRole('dialog', { name: 'In Stammdaten speichern' });
        await expect(dialog).toBeVisible();
        await expect(dialog.getByRole('radio', { name: 'Gespeicherten Textbaustein überschreiben' })).toHaveAttribute('aria-checked', 'true');
        await expect(dialog.getByRole('textbox', { name: /Name/ })).toHaveValue('Hinweis Statik');

        const speichern = dialog.getByRole('button', { name: 'Speichern', exact: true });
        await designPruefung(page, testInfo, 'textbaustein-im-bauabschnitt-stammdaten-dialog', { primaerAktion: speichern });

        const antwort = page.waitForResponse(r => r.url().endsWith('/api/textbausteine/4') && r.request().method() === 'PUT');
        await speichern.click();
        await antwort;
        expect(puts).toHaveLength(1);
        expect(puts[0]).toMatchObject({ name: 'Hinweis Statik', dokumenttypen: ['Rechnung'] });
        expect(String(puts[0].html)).toContain('Prüfstatik nach Absprache.');

        await expect(dialog).toHaveCount(0);
        await expect(page.getByText('Textbaustein „Hinweis Statik“ in den Stammdaten gespeichert.', { exact: false })).toBeVisible();
    });

    test('Textbaustein im Bauabschnitt per Ziehen vor die Leistung schieben', async ({ page }, testInfo) => {
        const { mitschrift } = await oeffneMitBauabschnitt(page);

        const reihenfolge = () => page.locator('[data-block-id="abschnitt-1"] [data-block-id]')
            .evaluateAll(els => els.map(e => e.getAttribute('data-block-id')));
        await expect.poll(reihenfolge).toEqual(['pos-1', 'text-1']);

        await karte(page, 'text-1').hover();
        const griff = karte(page, 'text-1').getByRole('button', { name: 'Textbaustein verschieben' });
        await expect(griff).toBeVisible();
        const start = await griff.boundingBox();
        const ziel = await karte(page, 'pos-1').boundingBox();
        if (!start || !ziel) throw new Error('Griff oder Leistung ohne Position');

        // dnd-kit startet erst nach 8 px Bewegung; danach schrittweise zum oberen Rand der Leistung.
        await page.mouse.move(start.x + start.width / 2, start.y + start.height / 2);
        await page.mouse.down();
        await page.mouse.move(start.x + start.width / 2, start.y + start.height / 2 - 12, { steps: 4 });
        await page.mouse.move(ziel.x + ziel.width / 2, ziel.y + 8, { steps: 12 });
        await expect(page.getByTestId('einfuegelinie')).toBeVisible();
        await designPruefung(page, testInfo, 'textbaustein-im-bauabschnitt-ziehen');
        await page.mouse.up();

        await expect.poll(reihenfolge).toEqual(['text-1', 'pos-1']);
        await expect(page.getByTestId('einfuegelinie')).toHaveCount(0);

        // Gespeichert wird die neue Reihenfolge im Bauabschnitt.
        expect(await gespeicherteKinder(page, mitschrift)).toEqual(['text-1', 'pos-1']);
    });

    test('Textbaustein in den zugeklappten Bauabschnitt ziehen, dann eine Leistung per Tastatur verschieben', async ({ page }, testInfo) => {
        const { mitschrift } = await oeffneMitBauabschnitt(page, MIT_TEXT_OBEN, false);

        // Maus: Textbaustein von der obersten Ebene auf den Kopf des zugeklappten Abschnitts.
        await karte(page, 'text-oben').hover();
        const griff = karte(page, 'text-oben').getByRole('button', { name: 'Textbaustein verschieben' });
        const start = await griff.boundingBox();
        const abschnitt = await karte(page, 'abschnitt-1').boundingBox();
        if (!start || !abschnitt) throw new Error('Griff oder Bauabschnitt ohne Position');
        await page.mouse.move(start.x + start.width / 2, start.y + start.height / 2);
        await page.mouse.down();
        await page.mouse.move(start.x + start.width / 2, start.y + start.height / 2 - 12, { steps: 4 });
        await page.mouse.move(abschnitt.x + abschnitt.width / 2, abschnitt.y + 24, { steps: 12 });
        await expect(karte(page, 'abschnitt-1').getByText('Hier ablegen')).toBeVisible();
        await page.mouse.up();
        await expect(karte(page, 'abschnitt-1').getByText('1 Leistung, 2 Textbausteine')).toBeVisible();
        await designPruefung(page, testInfo, 'bauabschnitt-kopf-hell', {
            primaerAktion: page.getByRole('button', { name: 'Versenden', exact: true }),
        });
        expect(await gespeicherteKinder(page, mitschrift)).toEqual(['pos-1', 'text-1', 'text-oben']);

        // Tastatur: Leistung mit Leertaste aufnehmen, Pfeil runter, Leertaste ablegen.
        // Die Leistung ist niedriger als die Textbausteine: Ein Pfeil muss trotzdem genau einen Platz weit gehen.
        await page.getByRole('button', { name: 'Aufklappen' }).click();
        const leistungGriff = page.getByRole('button', { name: 'Leistung „Mauerwerk erstellen“ verschieben' });
        const ansage = page.getByRole('status').filter({ hasText: 'Mauerwerk erstellen' });
        const linie = page.getByTestId('einfuegelinie');
        const kinder = () => page.locator('[data-block-id="abschnitt-1"] [data-block-id]')
            .evaluateAll(els => els.map(e => e.getAttribute('data-block-id')));
        /** Aufnehmen und warten, bis dnd-kit auf Pfeiltasten hört (Tasten-Horcher per setTimeout(0)). */
        const aufnehmen = async () => {
            await leistungGriff.focus();
            await page.keyboard.press('Space');
            await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ aufgenommen.');
            await expect(linie).toHaveCount(0);
            await dndKitTimerAbwarten(page, 0);
        };

        // Jeder Schritt wartet auf seine eindeutige Ansage (Ziel mit Textanfang) und die Lage der Einfügelinie.
        await aufnehmen();
        await page.keyboard.press('ArrowDown');
        await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ hinter Textbaustein „Die Statik stellt der Bauherr“.');
        await expect(karte(page, 'text-1').getByTestId('einfuegelinie')).toBeVisible();
        await expect(linie).toHaveCount(1);
        await page.keyboard.press('Space');
        await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ hinter Textbaustein „Die Statik stellt der Bauherr“ losgelassen.');
        await expect.poll(kinder).toEqual(['text-1', 'pos-1', 'text-oben']);
        expect(await gespeicherteKinder(page, mitschrift)).toEqual(['text-1', 'pos-1', 'text-oben']);

        // Escape bricht ab: Linie weg, Reihenfolge wie vorher.
        await aufnehmen();
        await page.keyboard.press('ArrowDown');
        await expect(karte(page, 'text-oben').getByTestId('einfuegelinie')).toBeVisible();
        await page.keyboard.press('Escape');
        await expect(page.getByRole('status').filter({ hasText: 'Verschieben abgebrochen.' })).toBeVisible();
        await expect(linie).toHaveCount(0);
        expect(await kinder()).toEqual(['text-1', 'pos-1', 'text-oben']);

        // Pfeil runter und hoch nehmen sich zurück, zwei Pfeile hoch sind ein Platz über dem alten.
        await aufnehmen();
        await page.keyboard.press('ArrowDown');
        await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ hinter Textbaustein „Anfahrt nach Aufwand“.');
        await expect(karte(page, 'text-oben').getByTestId('einfuegelinie')).toBeVisible();
        await page.keyboard.press('ArrowUp');
        await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ wieder am alten Platz.');
        await expect(linie).toHaveCount(0);
        await page.keyboard.press('ArrowUp');
        await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ vor Textbaustein „Die Statik stellt der Bauherr“.');
        await expect(karte(page, 'text-1').getByTestId('einfuegelinie')).toBeVisible();
        await designPruefung(page, testInfo, 'bauabschnitt-tastatur-verschieben');
        await page.keyboard.press('Space');
        await expect(ansage).toHaveText('Leistung „Mauerwerk erstellen“ vor Textbaustein „Die Statik stellt der Bauherr“ losgelassen.');
        await expect.poll(kinder).toEqual(['pos-1', 'text-1', 'text-oben']);
        expect(await gespeicherteKinder(page, mitschrift)).toEqual(['pos-1', 'text-1', 'text-oben']);
    });
});
