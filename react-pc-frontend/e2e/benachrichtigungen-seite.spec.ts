import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { OHNE_EMAILS, stubbeBenachrichtigungen } from './hilfen/benachrichtigungen';
import { designPruefung } from './hilfen/design';
import { inhalt } from './hilfen/seite';

/** Seite „Benachrichtigungen“: oben „Zu tun“, darunter „Neuigkeiten“, Themen als Filter. */

const abschnitt = (page: Page, name: string) => inhalt(page).getByRole('region', { name });

test('Aufgaben und Neuigkeiten getrennt, Sicherung mit vollem Text und Info', async ({ page }, info) => {
    await stubbeBenachrichtigungen(page, { nichtMitgeschickt: { EMAILS: 6, EMAILS_PROJECTS: 3 } });
    await page.goto('/benachrichtigungen');

    const zuTun = abschnitt(page, 'Zu tun');
    await expect(inhalt(page).getByText('6 zu tun, 15 Neuigkeiten')).toBeVisible();
    await expect(zuTun.getByRole('listitem')).toHaveCount(6);
    // Ohne Ziel: zwei Zeilen Text vom Server, kein Link.
    const sicherung = zuTun.getByRole('listitem').filter({ hasText: 'Sicherung nur teilweise' });
    await expect(sicherung.getByText(/Datenbank und Cloud-Ordner sind gesichert\./)).toBeVisible();
    await expect(sicherung.getByRole('link')).toHaveCount(0);
    await designPruefung(page, info, 'benachrichtigungen-seite', { primaerAktion: zuTun.getByRole('link', { name: 'Rechnung ansehen: RE-2026-014 überfällig' }) });

    await sicherung.getByRole('button', { name: 'Mehr zu: Sicherung & Updates' }).click();
    const erklaerung = page.getByRole('dialog', { name: 'Sicherung & Updates' });
    await expect(erklaerung).toContainText('Diese Meldungen sehen nur Admins.');
    await expect(erklaerung).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'benachrichtigungen-info-sicherung');
    await page.keyboard.press('Escape');

    await zuTun.getByRole('button', { name: 'Mehr zu: Zu tun' }).click();
    await expect(page.getByRole('dialog', { name: 'Zu tun' })).toBeInViewport({ ratio: 1 });
    await designPruefung(page, info, 'benachrichtigungen-info-zu-tun');
});

test('Klick irgendwo in der Zeile öffnet die Aufgabe, sie bleibt stehen', async ({ page }) => {
    const stub = await stubbeBenachrichtigungen(page);
    await page.goto('/benachrichtigungen');

    const zeile = abschnitt(page, 'Zu tun').getByRole('listitem').filter({ hasText: 'RE-2026-014' });
    // Leere Fläche rechts neben dem Text, nicht der Titel selbst.
    const box = (await zeile.boundingBox())!;
    await page.mouse.click(box.x + box.width / 2, box.y + box.height - 6);
    await expect(page).toHaveURL(/\/offeneposten/);
    await page.goBack();
    await expect(zeile).toBeVisible();
    expect(stub.geschrieben).toEqual([]);
});

test('Strg-Klick auf eine Neuigkeit öffnet einen neuen Tab und markiert sie als gelesen', async ({ page, context }) => {
    const stub = await stubbeBenachrichtigungen(page);
    await page.goto('/benachrichtigungen');

    const neuerTab = context.waitForEvent('page');
    await abschnitt(page, 'Neuigkeiten').getByRole('link', { name: 'Aufmaß Balkon' }).click({ modifiers: ['ControlOrMeta'] });
    expect((await neuerTab).url()).toContain('/kalender');
    await expect(page).toHaveURL(/\/benachrichtigungen$/);
    await expect(abschnitt(page, 'Neuigkeiten').getByText('Aufmaß Balkon')).toHaveCount(0);
    expect(stub.geschrieben).toEqual([{ weg: 'erledigt', body: { ids: ['TERMIN:123'] } }]);
});

test('„Später erinnern“ per Tastatur, „Rückgängig“ holt die Aufgabe zurück', async ({ page }, info) => {
    const stub = await stubbeBenachrichtigungen(page);
    await page.goto('/benachrichtigungen');

    const zuTun = abschnitt(page, 'Zu tun');
    const glocke = page.getByRole('button', { name: /^Benachrichtigungen/ });
    await expect(glocke).toHaveText('6');
    await zuTun.getByRole('button', { name: 'Später erinnern: RE-2026-014 überfällig' }).press('Enter');
    await expect(page.getByText('Erinnerung in 7 Tagen.')).toBeVisible();
    await expect(zuTun.getByText('RE-2026-014 überfällig')).toHaveCount(0);
    await expect(glocke).toHaveText('5');
    await expect(zuTun.getByRole('button', { name: 'Später erinnern: Sicherung nur teilweise' })).toBeFocused();
    await designPruefung(page, info, 'benachrichtigungen-rueckgaengig', { primaerAktion: page.getByRole('button', { name: 'Rückgängig' }) });

    await page.getByRole('button', { name: 'Rückgängig' }).click();
    await expect(zuTun.getByText('RE-2026-014 überfällig')).toBeVisible();
    await expect(glocke).toHaveText('6');
    expect(stub.geschrieben.map(g => g.weg)).toEqual(['erledigt', 'erledigt/zuruecknehmen']);
});

test('E-Mails aufklappen, alle Neuigkeiten als gelesen markieren und zurückholen', async ({ page }, info) => {
    const stub = await stubbeBenachrichtigungen(page, { nichtMitgeschickt: { EMAILS: 240 } });
    await page.goto('/benachrichtigungen');

    const neu = abschnitt(page, 'Neuigkeiten');
    const emails = neu.getByRole('button', { name: /^243 ungelesene E-Mails/ });
    await expect(emails).toContainText('Posteingang 242, Projekte 1');
    await emails.click();
    await expect(neu.getByRole('link', { name: 'Anfrage Treppengeländer' })).toBeVisible();
    await expect(neu.getByText('und 240 weitere')).toBeVisible();
    await neu.getByRole('link', { name: 'Posteingang: zur Übersicht' }).scrollIntoViewIfNeeded();
    await designPruefung(page, info, 'benachrichtigungen-emails-offen');

    await neu.getByRole('button', { name: 'Alle als gelesen markieren' }).click();
    await expect(page.getByText('246 Neuigkeiten als gelesen markiert.')).toBeVisible();
    await expect(neu.getByText('Nichts Neues.')).toBeVisible();
    await expect(abschnitt(page, 'Zu tun').getByRole('listitem')).toHaveCount(6);

    await page.getByRole('button', { name: 'Rückgängig' }).click();
    await expect(emails).toBeVisible();
    // Mehr als 200 auf einmal nimmt der Server nicht an.
    expect(stub.geschrieben.slice(1).map(g => [g.weg, g.body.ids.length])).toEqual([['erledigt/zuruecknehmen', 200], ['erledigt/zuruecknehmen', 46]]);
});

test('Themenfilter steht in der Adresse und übersteht das Neuladen', async ({ page }, info) => {
    await stubbeBenachrichtigungen(page);
    await page.goto('/benachrichtigungen');

    const themen = page.getByRole('group', { name: 'Nach Thema filtern' });
    await themen.getByRole('button', { name: /^Finanzen/ }).click();
    await expect(page).toHaveURL(/\?thema=finanzen$/);
    await page.reload();
    await expect(themen.getByRole('button', { name: /^Finanzen/ })).toHaveAttribute('aria-pressed', 'true');
    await expect(abschnitt(page, 'Zu tun').getByRole('listitem')).toHaveCount(1);
    await expect(abschnitt(page, 'Neuigkeiten').getByText('Nichts Neues.')).toBeVisible();
    await designPruefung(page, info, 'benachrichtigungen-filter');
});

test('nichts zu tun und gar nichts offen sehen verschieden aus', async ({ page }, info) => {
    await stubbeBenachrichtigungen(page, { meldungen: OHNE_EMAILS });
    await page.goto('/benachrichtigungen');
    await expect(abschnitt(page, 'Zu tun').getByText('Nichts zu tun.')).toBeVisible();
    await abschnitt(page, 'Neuigkeiten').getByRole('button', { name: 'Alle als gelesen markieren' }).click();
    await expect(inhalt(page).getByText('Alles erledigt.')).toBeVisible();
    await page.getByRole('button', { name: 'Meldung schließen' }).click();
    await designPruefung(page, info, 'benachrichtigungen-leer');
});

test('Server nicht erreichbar: Fehlermeldung mit „Neu laden“', async ({ page }, info) => {
    const stub = await stubbeBenachrichtigungen(page);
    stub.gestoert = true;
    await page.goto('/benachrichtigungen');
    const fehler = inhalt(page).getByRole('alert');
    await expect(fehler).toContainText('Benachrichtigungen konnten nicht geladen werden.');
    await designPruefung(page, info, 'benachrichtigungen-fehler');
    stub.gestoert = false;
    await fehler.getByRole('button', { name: 'Neu laden' }).click();
    await expect(abschnitt(page, 'Zu tun')).toBeVisible();
});
