import type { Page } from '@playwright/test';
import type { SkontoVorgabe } from '../../src/lib/skonto';

/** Auslieferungszustand: Im Betrieb gibt es kein Skonto. */
export const KEIN_SKONTO: SkontoVorgabe = { modus: 'AUS', prozent: null, tage: null };
export const SKONTO_JE_KUNDE: SkontoVorgabe = { modus: 'JE_KUNDE', prozent: 2, tage: 10 };

/**
 * `GET /api/firma/skonto`, das Kundenakte, Kundenformular und Rechnungen laden. Erst nach den übrigen
 * Stubs aufrufen: Playwright nimmt die zuletzt angemeldete Route zuerst.
 */
export async function stubbeSkonto(page: Page, vorgabe: SkontoVorgabe = KEIN_SKONTO): Promise<void> {
    await page.route('**/api/firma/skonto', route => route.fulfill({ contentType: 'application/json', body: JSON.stringify(vorgabe) }));
}
