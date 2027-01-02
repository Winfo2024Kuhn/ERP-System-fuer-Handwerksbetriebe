import type { Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeOffeneArtikelnummern } from './hilfen/api';
import { designPruefung } from './hilfen/design';
import { pdfMitSeiten } from './hilfen/pdf';

/**
 * Das Programm konnte ein Werkstoffzeugnis nicht lesen: Die Glocke führt direkt dorthin, das Material
 * wird von Hand eingetragen. /api ist gestubbt, nur Fantasienamen (DSGVO).
 */

const BASIS = '/api/werkstoffzeugnisse';
const PDF = pdfMitSeiten(['Abnahmeprüfzeugnis', 'Blatt 2']);
const json = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

test('Nicht gelesenes Zeugnis: aus der Glocke öffnen, Material eintragen, ändern und löschen', async ({ page }, testInfo) => {
    const dokument = {
        id: 42, typ: 'WERKSTOFFZEUGNIS', originalDateiname: 'scan.pdf', uploadDatum: '2026-11-02T10:00:00',
        geschaeftsdaten: { dokumentNummer: 'WZ-2026-9', dokumentDatum: '2026-11-02' }, projektAnteile: [], verknuepfteDokumente: [],
    };
    // Ohne Material trägt der Teil einen Platzhalter mit seinem Namen.
    const platzhalter = {
        id: 100, bezeichnung: 'scan.pdf', werkstoff: null, charge: null, abmessung: null, artikelnummer: null, menge: null, einheit: null, vonHand: false, platzhalter: true,
        zuordnung: { stand: 'OFFEN', herkunft: null, von: null, am: null, vorschlaege: [], positionen: [] },
    };
    let zeilen: Record<string, unknown>[] = [platzhalter];
    let version = 1;
    const mitschrift: string[] = [];
    await page.route('**/api/**', route => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname;
        if (pfad === '/api/auth/me') return json(route, { id: 1, username: 'anna.buero', displayName: 'Anna Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        if (pfad === '/api/notifications/summary') {
            return json(route, {
                totalCount: 1, zuTunCount: 1,
                categories: [{ type: 'WERKSTOFFZEUGNISSE_PRUEFEN', label: 'Werkstoffzeugnisse prüfen', count: 1, zuTunCount: 1, icon: 'FileBadge', link: '/benachrichtigungen?thema=lieferanten' }],
                recentItems: [{ id: 'WERKSTOFFZEUGNIS_PRUEFEN:42', type: 'WERKSTOFFZEUGNIS_PRUEFEN', title: 'WZ-2026-9', subtitle: 'Musterstahl GmbH, konnte nicht gelesen werden', timestamp: '2026-12-31T09:00:00', art: 'ZU_TUN', wegklicken: 'SPAETER', link: '/lieferanten?lieferantId=7&tab=dokumente&dokument=42' }],
            });
        }
        if (pfad.endsWith('/download') || pfad.endsWith('/pdf')) return route.fulfill({ status: 200, contentType: 'application/pdf', body: PDF });
        if (pfad === '/api/lieferanten/7/dokumente') return json(route, [dokument]);
        if (pfad === '/api/lieferanten/7') return json(route, { id: 7, lieferantenname: 'Musterstahl GmbH', lieferantenTyp: 'Lieferant', rollen: [], emailAnzahl: 0, notizen: [], kundenEmails: [], dokumenteAnzahl: 1 });
        if (pfad.startsWith('/api/datensatz-locks/')) return json(route, { status: 'ACQUIRED', holderUserId: 1, holderDisplayName: 'Anna Büro', acquiredAt: '2026-12-31T09:00:00Z', lastHeartbeatAt: '2026-12-31T09:00:00Z' });
        if (pfad.startsWith(BASIS) && request.method() !== 'GET') {
            mitschrift.push(`${request.method()} ${pfad.slice(BASIS.length)}`);
            version++;
            if (request.method() === 'DELETE') { zeilen = [platzhalter]; return route.fulfill({ status: 204, body: '' }); }
            zeilen = [{
                ...request.postDataJSON() as object, id: 101, vonHand: true, platzhalter: false,
                zuordnung: { stand: 'ZUGEORDNET', herkunft: 'AUTOMATISCH', von: null, am: null, vorschlaege: [], positionen: [{
                    positionId: 31, dokumentId: 11, dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-2026-100', positionNr: 1, bezeichnung: 'Flachstahl 50x5',
                    artikelnummer: null, werkstoff: 'S235JR', abmessung: '50x5', charge: null, menge: 12.5, einheit: 'm',
                }] },
            }];
            return json(route, zeilen[0], request.method() === 'POST' ? 201 : 200);
        }
        if (pfad === `${BASIS}/42`) {
            return json(route, {
                dokumentId: 42, version, seitenGesamt: 2, stand: 'NICHT_GELESEN', vonHand: false, bearbeitetVon: null, bearbeitetAm: null, aufteilbar: true, nichtAufteilbarGrund: null,
                offeneSeiten: [], originalUrl: `${BASIS}/42/pdf`, darfBearbeiten: true,
                teile: [{ id: 1, nr: 1, seiten: null, bezeichnung: 'scan.pdf', art: null, unsicher: false, pdfUrl: `${BASIS}/teile/1/pdf`, zeilen }],
            });
        }
        return json(route, []);
    });
    await stubbeOffeneArtikelnummern(page);
    await page.goto('/benachrichtigungen');
    await page.getByRole('link', { name: /^Zeugnis prüfen/ }).click();

    const modal = page.getByRole('dialog', { name: 'Dokument bearbeiten' });
    const hinweis = modal.getByRole('note').filter({ hasText: 'Das Zeugnis konnte nicht gelesen werden.' });
    await expect(hinweis).toBeVisible();
    await expect(modal.getByText('Noch kein Material eingetragen.')).toBeVisible();
    await expect(modal.getByText('Noch keine passende Position gefunden')).toHaveCount(0);
    await expect(hinweis.getByRole('button', { name: 'Aufteilung bearbeiten' })).toBeEnabled();
    await hinweis.scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'zeugnis-nicht-gelesen');

    await hinweis.getByRole('button', { name: 'Material hinzufügen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Material hinzufügen' });
    const speichern = dialog.getByRole('button', { name: 'Speichern' });
    await expect(dialog.getByRole('textbox', { name: 'Bezeichnung' })).toBeFocused();
    await expect(speichern).toBeDisabled();
    // Das Zeugnis steht zum Abschreiben daneben.
    await expect(dialog.locator('canvas').first()).toBeVisible();
    await designPruefung(page, testInfo, 'zeugnis-material-hinzufuegen', { primaerAktion: speichern });
    await dialog.getByRole('textbox', { name: 'Bezeichnung' }).fill('Flachstahl 50x5');
    await dialog.getByRole('textbox', { name: 'Menge' }).fill('12,5');
    await dialog.getByRole('textbox', { name: 'Einheit' }).fill('m');
    await speichern.click();
    await expect(dialog).toHaveCount(0);
    const zeile = modal.getByRole('group', { name: 'Flachstahl 50x5' });
    await expect(zeile).toContainText('12,5');
    await expect(zeile).toContainText('Automatisch zugeordnet');
    await zeile.scrollIntoViewIfNeeded();
    await designPruefung(page, testInfo, 'zeugnis-material-von-hand');

    await zeile.getByRole('button', { name: 'Material „Flachstahl 50x5“ bearbeiten' }).click();
    const bearbeiten = page.getByRole('dialog', { name: 'Material bearbeiten' });
    await bearbeiten.getByRole('textbox', { name: 'Charge' }).fill('998877');
    await bearbeiten.getByRole('button', { name: 'Speichern' }).click();
    await expect(zeile).toContainText('Charge 998877');

    await zeile.getByRole('button', { name: 'Material „Flachstahl 50x5“ löschen' }).click();
    await page.getByRole('dialog', { name: 'Material löschen?' }).getByRole('button', { name: 'Löschen' }).click();
    await expect(modal.getByText('Noch kein Material eingetragen.')).toBeVisible();
    expect(mitschrift).toEqual(['POST /teile/1/zeilen', 'PUT /zeilen/101', 'DELETE /zeilen/101']);
    await modal.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(modal).toHaveCount(0);
    await expect(page).not.toHaveURL(/dokument=/);
});
