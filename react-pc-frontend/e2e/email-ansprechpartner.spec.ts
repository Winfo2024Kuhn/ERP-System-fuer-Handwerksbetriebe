import type { Page } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { keinHorizontalerUeberlauf, uebergaengeAusklingenLassen } from './hilfen/design';
import { oeffneDokumentEditor, stubbeDokumentEditorApi } from './hilfen/dokument-editor';
import { kopfAktion } from './hilfen/kopfleiste';
import { json } from './hilfen/postfaecher';

/**
 * Angebot verschicken und dabei den Ansprechpartner wechseln: Empfänger und Anrede ziehen mit,
 * der übrige Text bleibt. /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */

const leer = { telefon: null, mobiltelefon: null, notiz: null, geburtstag: null };
const PERSONEN = [
    { ...leer, id: 1, anrede: 'HERR', vorname: 'Max', nachname: 'Mustermann', aufgabe: 'Bauleitung', email: 'max@musterbau.example', hauptansprechpartner: true },
    { ...leer, id: 2, anrede: 'FRAU', vorname: 'Erika', nachname: 'Musterfrau', aufgabe: 'Einkauf', email: 'erika@musterbau.example', hauptansprechpartner: false },
    { ...leer, id: 3, anrede: null, vorname: 'Otto', nachname: 'Muster', aufgabe: 'Buchhaltung', email: null, hauptansprechpartner: false },
];
const VORLAGE = '<p>Sehr geehrter Herr Max Mustermann,</p><p>im Anhang finden Sie unser Angebot.</p>';

async function waehle(page: Page, name: RegExp) {
    await page.getByRole('combobox', { name: 'Ansprechpartner' }).click();
    await page.getByRole('option', { name }).click();
}

test('Angebot verschicken: anderer Ansprechpartner bekommt die Mail mit seiner Anrede', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0002', kundeId: 7, kundenName: 'Musterbau GmbH' } });
    await page.route('**/api/kunden/7', route => json(route, {
        id: 7, kundennummer: 'K-1007', name: 'Musterbau GmbH', ansprechspartner: 'Max Mustermann', anredeAnschreiben: 'HERR', kundenEmails: ['info@musterbau.example'],
    }));
    await page.route('**/api/kunden/7/ansprechpartner', route => json(route, PERSONEN));
    await page.route('**/api/dokument-generator/pdf', route => route.fulfill({ status: 200, contentType: 'application/pdf', body: Buffer.from('%PDF-1.4\n%%EOF') }));
    await page.route('**/api/email/template', route => json(route, { subject: 'Angebot', body: VORLAGE }));
    await page.route('**/api/ausgangs-dokumente/1/pdf-speichern', route => json(route, { dateiname: 'abc.pdf' }));
    await oeffneDokumentEditor(page);
    await kopfAktion(page, 'Versenden', /Per E-Mail senden/);
    await page.getByRole('dialog', { name: /online annehmen können/ }).getByRole('button', { name: /Nein, nur das PDF schicken/ }).click();

    // Ohne designPruefung: Das Mail-Fenster hat kein role="dialog", die Seite dahinter zählte sonst mit.
    const foto = async (name: string) => {
        await uebergaengeAusklingenLassen(page);
        await page.screenshot({ path: `${info.project.outputDir}/design/${name}--${info.project.name}.png` });
        await keinHorizontalerUeberlauf(page);
    };
    const wahl = page.getByRole('combobox', { name: 'Ansprechpartner' });
    const empfaenger = page.getByTestId('empfaenger-kaertchen');
    const editor = page.getByRole('textbox', { name: 'Nachricht' });
    await expect(wahl).toHaveText(/Max Mustermann · Bauleitung/);
    await expect(empfaenger).toHaveText([/max@musterbau\.example/]);
    await foto('email-ansprechpartner-haupt');

    await wahl.click();
    await expect(page.getByRole('option')).toHaveCount(3);
    await foto('email-ansprechpartner-auswahl');
    await page.getByRole('option', { name: /Erika Musterfrau/ }).click();
    await expect(empfaenger).toHaveText([/erika@musterbau\.example/]);
    await expect(editor).toContainText('Sehr geehrte Frau Erika Musterfrau,');
    await expect(editor).not.toContainText('Max Mustermann');
    await expect(editor).toContainText('im Anhang finden Sie unser Angebot.');

    // Ohne Adresse: Hinweis statt stiller Lücke.
    await waehle(page, /Otto Muster/);
    await expect(page.getByText('Für Otto Muster ist keine E-Mail-Adresse hinterlegt. Die Mail geht weiter an den Empfänger oben.')).toBeVisible();
    await foto('email-ansprechpartner-ohne-adresse');

    await page.getByRole('button', { name: 'Mehr zu: Ansprechpartner' }).click();
    await expect(page.getByRole('dialog', { name: 'Ansprechpartner' })).toBeVisible();
    await foto('email-ansprechpartner-info');
});

for (const { art, replyEmailId } of [{ art: 'Entwurf', replyEmailId: null }, { art: 'Antwort-Entwurf', replyEmailId: 3 }]) {
    test(`${art}: ein anderer Kunde unter „Gehört zu“ ändert den gespeicherten Empfänger nicht`, async ({ page }, info) => {
        const entwurf = {
            id: 42, recipient: 'info@musterbau.example', cc: '', subject: 'Rückfrage zur Treppe', body: VORLAGE, fromAddress: 'betrieb@example.com',
            projektId: 5, anfrageId: null, replyEmailId, updatedAt: '2026-09-14T12:00:00', attachments: [],
        };
        const antworten: Record<string, unknown> = {
            '/api/emails/drafts': [entwurf], '/api/emails/drafts/count': { count: 1 }, '/api/emails/drafts/42': entwurf, '/api/emails/stats': { inboxCount: 0 },
            '/api/projekte/5': { id: 5, bauvorhaben: 'Treppe', kunde: 'Musterbau GmbH', kundenId: 7, kundenEmails: ['info@musterbau.example'] },
            '/api/projekte/6': { id: 6, bauvorhaben: 'Balkon', kunde: 'Anders GmbH', kundenId: 9, kundenEmails: ['info@anders.example'] },
            '/api/projekte/simple': [{ id: 6, bauvorhaben: 'Balkon', auftragsnummer: 'A-6', kunde: 'Anders GmbH' }],
            '/api/kunden/7/ansprechpartner': PERSONEN,
            '/api/kunden/9/ansprechpartner': [{ ...PERSONEN[0], id: 30, vorname: 'Otto', nachname: 'Muster', email: 'otto@anders.example' }],
        };
        await page.route('**/api/**', route => json(route, antworten[new URL(route.request().url()).pathname] ?? []));
        await page.goto('/emails/drafts');
        await page.getByText('Rückfrage zur Treppe', { exact: true }).click();
        const empfaenger = page.getByTestId('empfaenger-kaertchen');
        await expect(empfaenger).toHaveText([/info@musterbau\.example/]);
        await page.getByRole('button', { name: 'Zuordnung wechseln' }).click();
        const geladen = page.waitForResponse('**/api/projekte/6');
        await page.getByRole('button', { name: /Balkon/ }).click();
        await geladen;

        const hinweis = page.getByText('Anderer Kunde gewählt. Prüf den Empfänger und die Anrede.');
        if (replyEmailId) await expect(page.getByRole('button', { name: 'E-Mail senden' })).toBeEnabled();
        else await expect(hinweis).toBeVisible();
        await expect(hinweis).toHaveCount(replyEmailId ? 0 : 1);
        await expect(empfaenger).toHaveText([/info@musterbau\.example/]);
        await expect(page.getByRole('textbox', { name: 'Nachricht' })).toContainText('Sehr geehrter Herr Max Mustermann,');
        await uebergaengeAusklingenLassen(page);
        await page.screenshot({ path: `${info.project.outputDir}/design/email-kundenwechsel-${replyEmailId ? 'antwort' : 'entwurf'}--${info.project.name}.png` });
        await keinHorizontalerUeberlauf(page);
    });
}
