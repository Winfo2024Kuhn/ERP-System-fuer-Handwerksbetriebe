import type { Page } from '@playwright/test';

/** Die drei Menüs der Kopfleiste im Dokumenteditor. */
export type KopfMenue = 'Einfügen' | 'Weitere Aktionen' | 'Versenden';

/** Öffnet ein Menü der Kopfleiste und wählt einen Eintrag, z. B. `kopfAktion(page, 'Versenden', /PDF herunterladen/)`. */
export async function kopfAktion(page: Page, menue: KopfMenue, eintrag: string | RegExp): Promise<void> {
    await page.getByRole('button', { name: menue, exact: true }).click();
    await page.getByRole('menu').getByRole('menuitem', { name: eintrag }).click();
}

/** Fügt über „Einfügen“ einen Eintrag aus einem Auswahlfenster ein und schließt es mit „Fertig“. */
export async function einfuegenUndFertig(page: Page, art: 'Leistung' | 'Textbaustein' | 'Stundensatz', eintrag: string | RegExp): Promise<void> {
    await kopfAktion(page, 'Einfügen', art);
    await page.getByRole('button', { name: eintrag }).click();
    await page.getByRole('group', { name: 'Auswahl abschließen' }).getByRole('button', { name: 'Schließen' }).click();
}
