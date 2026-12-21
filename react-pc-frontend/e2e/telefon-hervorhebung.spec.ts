import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';
import { KUNDE_MAX, stubbeTelefonApi, type Anruf } from './hilfen/telefon';

/**
 * Link aus der Glocke auf einen älteren Anruf (Issue #484): Er steht nicht auf der ersten
 * Seite (50 Anrufe), wird einzeln geholt und oben hervorgehoben gezeigt. Nur Dummy-Daten.
 */

const zwei = (n: number) => String(n).padStart(2, '0');

/** 50 ältere Anrufe aus dem Juni, der letzte (ID 149) liegt damit auf Seite 2. */
function aeltereAnrufe(kontakt: unknown = null): Anruf[] {
    return Array.from({ length: 50 }, (_, i) => ({
        id: 100 + i, zeitpunkt: `2026-06-${zwei(28 - Math.floor(i / 2))}T${zwei(8 + (i % 2))}:15:00`, art: 'ANGENOMMEN', anrufbeantworter: null,
        nummer: `0931 55${zwei(i)}000`, eigeneNummer: '0931 7654321', dauerMinuten: 2,
        nameFritzbox: i === 49 ? 'Erika Mustermann' : null, zuordnung: kontakt ? 'AUTOMATISCH' : 'KEINE', kontakt, kandidaten: [], sprachnachrichtId: null,
    }));
}

test('Link auf einen älteren Anruf zeigt ihn oben hervorgehoben, auch nach „Mehr laden“ nur einmal', async ({ page }, info) => {
    await stubbeTelefonApi(page, { zusatzAnrufe: aeltereAnrufe() });
    const einzeln = page.waitForResponse((r) => r.url().endsWith('/api/telefon/anrufe/149'));
    await page.goto('/telefon/anrufe?anruf=149');
    expect((await einzeln).status()).toBe(200);

    const tabelle = inhalt(page).getByRole('table');
    const erste = tabelle.locator('tbody tr').first();
    await expect(erste).toHaveAttribute('data-hervorgehoben', 'true');
    await expect(erste).toContainText('Erika Mustermann');
    await expect(erste).toContainText('0931 5549000');
    await expect(erste).toBeInViewport();
    await expect(inhalt(page).getByText('51 von 55 angezeigt')).toBeVisible();

    await designPruefung(page, info, 'telefon-hervorhebung-aelterer-anruf', { primaerAktion: page.getByRole('button', { name: 'Anrufe abrufen' }) });

    await inhalt(page).getByRole('button', { name: 'Mehr laden' }).click();
    await expect(inhalt(page).getByText('55 von 55 angezeigt')).toBeVisible();
    await expect(tabelle.locator('tbody tr')).toHaveCount(55);
    // Die Nummer des älteren Anrufs steht nur einmal da, oben.
    await expect(tabelle.locator('tbody tr', { hasText: '0931 5549000' })).toHaveCount(1);
});

test('Link in die Kundenakte (?anruf=) öffnet den Reiter „Anrufe“ mit dem älteren Anruf oben', async ({ page }, info) => {
    await stubbeTelefonApi(page, { zusatzAnrufe: aeltereAnrufe(KUNDE_MAX) });
    const einzeln = page.waitForResponse((r) => r.url().endsWith('/api/telefon/anrufe/149'));
    await page.goto('/kunden?kundeId=7&anruf=149');
    expect((await einzeln).status()).toBe(200);

    const liste = inhalt(page).getByRole('list', { name: 'Anrufe und Nachrichten' });
    const erste = liste.locator(':scope > li').first();
    await expect(erste).toHaveAttribute('data-hervorgehoben', 'true');
    await expect(erste).toContainText('0931 5549000');
    await expect(erste).toBeInViewport();
    await designPruefung(page, info, 'telefon-hervorhebung-kundenakte');
});
