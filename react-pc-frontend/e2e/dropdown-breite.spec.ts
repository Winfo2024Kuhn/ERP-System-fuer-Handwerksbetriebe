import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { SACHKONTEN, stubbeKasse } from './hilfen/kasse';
import { spacelosesWort } from './hilfen/testdaten';

/**
 * Verbindliche Zusicherung fuer select-custom.tsx, geprueft an „Konto für eigenes Geld“ in den
 * Kassen-Einstellungen: Mit langen Kontonamen schneidet das Dropdown weder Optionen ab noch ragt
 * es aus dem Viewport, und am unteren Bildschirmrand klappt es nach oben auf.
 *
 * Alle Namen sind Dummy-Daten (DSGVO).
 */

// Bindestrichloses Testwort -- siehe kriterien.md "Layout: sechs Fallen". 120 Zeichen liegen sicher
// ueber der 480px-Deckelung des Panels; erst dann greift der Unterschied zwischen min-w-0 und dessen Fehlen.
const KONTEN = ['Privateinlage und Rückzahlungen aus dem Vorjahr', spacelosesWort(120, 'Konto'), 'Privatentnahme allgemein', 'Privatsteuern', 'Eigenverbrauch']
    .map((bezeichnung, i) => ({ id: 21 + i, nummer: String(1890 + i), bezeichnung, kontoTyp: 'PRIVAT', aktiv: true, sortierung: i }));

/** Oeffnet die Einstellungen und liefert den (noch nicht geklickten) Konto-Ausloeser. */
async function findeKontoAusloeser(page: Page, konten: typeof KONTEN) {
    await stubbeKasse(page, {
        sonst: (route, pfad) => pfad === '/api/buchhaltung/sachkonten'
            ? route.fulfill({ contentType: 'application/json', body: JSON.stringify([...SACHKONTEN, ...konten]) }) : undefined,
    });
    await page.goto('/kasse');
    await page.getByRole('button', { name: 'Weitere' }).click();
    await page.getByRole('menuitem', { name: 'Kassen-Einstellungen' }).click();
    const ausloeser = page.getByRole('combobox', { name: 'Konto für eigenes Geld' });
    await expect(ausloeser).toBeVisible();
    return ausloeser;
}

test('Konto-Dropdown waechst mit dem Inhalt und bleibt vollstaendig im Viewport', async ({ page }, info) => {
    const ausloeser = await findeKontoAusloeser(page, KONTEN);
    await ausloeser.click();

    const panel = page.getByRole('listbox');
    await expect(panel).toBeVisible();

    // 1) Keine Option ist abgeschnitten.
    const optionen = panel.getByRole('option');
    for (let i = 0; i < await optionen.count(); i++) {
        const masse = await optionen.nth(i).evaluate(el => ({
            scroll: el.scrollWidth, client: el.clientWidth, text: el.textContent,
        }));
        expect(masse.scroll, `Option "${masse.text}" laeuft ueber`).toBeLessThanOrEqual(masse.client);
    }

    // 2) Das Dropdown liegt vollstaendig im Viewport.
    const rahmen = await panel.boundingBox();
    const sicht = page.viewportSize()!;
    expect(rahmen!.x).toBeGreaterThanOrEqual(0);
    expect(rahmen!.y).toBeGreaterThanOrEqual(0);
    expect(rahmen!.x + rahmen!.width).toBeLessThanOrEqual(sicht.width);
    expect(rahmen!.y + rahmen!.height).toBeLessThanOrEqual(sicht.height);

    await designPruefung(page, info, 'dropdown-offen');
});

test('Konto-Dropdown klappt am unteren Bildschirmrand nach oben auf', async ({ page }) => {
    // Wenige Konten: das Panel bleibt kurz, damit sich in einem verkuerzten
    // Viewport zuverlaessig "oben genug Platz, unten zu wenig" einstellt.
    const ausloeser = await findeKontoAusloeser(page, KONTEN.slice(0, 1));

    // Der Modal-Dialog ist vertikal zentriert (items-center) und wird ab
    // max-h-[95vh] intern gestaucht/scrollbar -- ein ausreichend kurzer
    // Viewport sorgt dafuer, dass der Ausloeser nah am unteren Rand landet,
    // unabhaengig von der konkreten Bildschirmgroesse des Playwright-Projekts.
    const urspruenglich = page.viewportSize()!;
    await page.setViewportSize({ width: urspruenglich.width, height: 380 });
    const ausloeserRahmen = (await ausloeser.boundingBox())!;

    await ausloeser.click();
    const panel = page.getByRole('listbox');
    await expect(panel).toBeVisible();
    const rahmen = (await panel.boundingBox())!;

    expect(rahmen.y, 'Panel soll nicht ueber den oberen Bildschirmrand ragen').toBeGreaterThanOrEqual(0);
    expect(
        rahmen.y + rahmen.height,
        'Panel soll oberhalb des Ausloesers enden (Hochklappen statt Abschneiden am unteren Rand)',
    ).toBeLessThanOrEqual(ausloeserRahmen.y);
});
