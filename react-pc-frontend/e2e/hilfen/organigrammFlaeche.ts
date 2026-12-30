import type { Page } from '@playwright/test';
import { expect } from './test';

// Handgriffe auf der Zeichenfläche des Organigramm-Editors.

export const flaeche = (page: Page) => page.getByTestId('zeichenflaeche');
export const aufBlatt = (page: Page, text: string) => flaeche(page).locator('.react-flow__node').filter({ hasText: text });
export const speichern = (page: Page) => page.getByRole('button', { name: 'Speichern', exact: true });

export async function oeffne(page: Page) {
    await page.goto('/organigramm-editor');
    await expect(page.getByTestId('blatt')).toBeVisible();
}

export async function mitte(page: Page, text: string) {
    const kasten = (await aufBlatt(page, text).boundingBox())!;
    return { x: kasten.x + kasten.width / 2, y: kasten.y + kasten.height / 2, ...{ kasten } };
}

/** Zieht mit der Maus in kleinen Schritten, wie eine Hand. `vorLoslassen` prüft den Stand mitten im Zug. */
export async function ziehe(page: Page, von: { x: number; y: number }, nach: { x: number; y: number }, vorLoslassen?: () => Promise<void>) {
    await page.mouse.move(von.x, von.y);
    await page.mouse.down();
    await page.mouse.move(nach.x, nach.y, { steps: 12 });
    await vorLoslassen?.();
    await page.mouse.up();
}

/** Baustein aus der linken Leiste ziehen. Mit Mauspunkten, weil über dem Blatt die Zeichenfläche die Ablage annimmt. */
export async function zieheBaustein(page: Page, name: RegExp, nach: { x: number; y: number }) {
    const baustein = page.getByRole('button', { name });
    await baustein.scrollIntoViewIfNeeded();
    const kasten = (await baustein.boundingBox())!;
    await ziehe(page, { x: kasten.x + 40, y: kasten.y + kasten.height / 2 }, nach);
}
