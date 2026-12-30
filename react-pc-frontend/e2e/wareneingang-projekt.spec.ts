import { designPruefung } from './hilfen/design';
import { PROJEKT_ID, stubProjektApi } from './hilfen/projektStub';
import { test, expect } from './hilfen/test';
import { LIEFERUNGEN, stubbeWareneingang } from './hilfen/wareneingang';

/** Projekt → „Wareneingang“: Nachweis am Bildschirm, wer die Ware für dieses Projekt geprüft hat. Nur Dummy-Daten. */

test('Projekt: Reiter öffnen und die Lieferung mit den Positionen dieses Projekts ansehen', async ({ page }, testInfo) => {
    await stubProjektApi(page);
    const { gesucht } = await stubbeWareneingang(page, { lieferungen: LIEFERUNGEN.filter(l => l.projekte.some(p => p.id === PROJEKT_ID)) });
    await page.goto(`/projekte?projektId=${PROJEKT_ID}`);
    await page.getByRole('button', { name: 'Wareneingang', exact: true }).click();
    const eintrag = page.getByRole('button', { name: /Lieferschein 4711/ });
    await expect(eintrag).toBeVisible();
    expect(gesucht.every(p => p.get('projektId') === String(PROJEKT_ID))).toBe(true);
    await designPruefung(page, testInfo, 'projekt-wareneingang');
    await eintrag.click();
    const fenster = page.getByRole('dialog', { name: /Lieferschein 4711/ });
    await expect(fenster.getByText('Hier stehen nur die Positionen dieses Projekts. Die Lieferung enthält noch weitere.')).toBeVisible();
    await expect(fenster.getByText(/Kontrolliert von Max Mustermann am 01\.12\.2026/)).toBeVisible();
    await designPruefung(page, testInfo, 'projekt-wareneingang-lieferung');
    await page.goBack();
    await expect(fenster).toHaveCount(0);
    await expect(eintrag).toBeVisible();
});

test('Projekt ohne Lieferung: erklärt, wann hier etwas steht', async ({ page }, testInfo) => {
    await stubProjektApi(page);
    await stubbeWareneingang(page);
    await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=wareneingang`);
    await expect(page.getByText('Noch keine Lieferung zu diesem Projekt.')).toBeVisible();
    await designPruefung(page, testInfo, 'projekt-wareneingang-leer');
});
