import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { json, stubbeEmailCenter } from './hilfen/postfaecher';

/**
 * „Antwort schreiben“: Beim Antworten schlägt die KI fertige Antworten vor, eine wird übernommen.
 * Was die KI nicht weiß, steht als Lücke da und hält das Senden auf. Nur Dummy-Daten (DSGVO).
 */

const VORSCHLAEGE = [
    { titel: 'Zusagen', body: '<p>Guten Tag Frau Musterfrau,</p><p>vielen Dank für Ihre Anfrage. Das Angebot für das Balkongeländer schicken wir Ihnen bis [Termin eintragen].</p>' },
    { titel: 'Nachfragen', body: '<p>Guten Tag Frau Musterfrau,</p><p>gern machen wir Ihnen ein Angebot. Dafür brauchen wir noch zwei Angaben:</p><ul><li>Wie lang ist das Geländer?</li><li>Soll es verzinkt oder farbig beschichtet sein?</li></ul><p>Am einfachsten ist ein Foto vom Balkon.</p>' },
    { titel: 'Termin vor Ort vorschlagen', body: '<p>Guten Tag Frau Musterfrau,</p><p>gern. Am besten messen wir vor Ort. Passt Ihnen [Termin eintragen]?</p>' },
];

test('Antworten: Vorschläge ansehen, einen übernehmen, Lücke füllen und senden', async ({ page }, info) => {
    const stub = await stubbeEmailCenter(page);
    const anfragen: Record<string, unknown>[] = [];
    let freigeben: () => void = () => {};
    const warten = new Promise<void>(fertig => { freigeben = fertig; });
    await page.route('**/api/email/ki-antworten', async route => {
        anfragen.push(route.request().postDataJSON() as Record<string, unknown>);
        await warten;
        await json(route, { vorschlaege: VORSCHLAEGE });
    });
    await page.goto('/emails/inbox/701');
    await page.getByRole('button', { name: 'Antworten', exact: true }).first().click();
    const editor = page.getByRole('textbox', { name: 'Nachricht' });
    await expect(editor).toContainText('Können Sie uns ein Angebot machen?');
    await designPruefung(page, info, 'email-ki-antwort-knopf', { primaerAktion: page.getByRole('button', { name: /E-Mail senden/ }) });

    await page.getByRole('button', { name: 'Antwort schreiben', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: 'Antwort schreiben' });
    await expect(dialog.getByText('Die KI schreibt Vorschläge …')).toBeAttached();
    await designPruefung(page, info, 'email-ki-antwort-laden');
    freigeben();
    await expect(dialog.getByRole('list', { name: 'Vorschläge' }).getByRole('listitem').filter({ has: page.getByRole('button') })).toHaveCount(3);
    await designPruefung(page, info, 'email-ki-antwort-auswahl', { primaerAktion: dialog.getByRole('button', { name: 'Übernehmen: Zusagen' }) });
    expect(anfragen).toEqual([expect.objectContaining({ verlauf: expect.stringContaining('Können Sie uns ein Angebot machen?'), stichworte: null })]);

    await dialog.getByRole('button', { name: 'Übernehmen: Zusagen' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(editor).toContainText('schicken wir Ihnen bis [Termin eintragen].');
    await expect(editor).toContainText('Können Sie uns ein Angebot machen?');
    await expect(page.getByText('Antwort übernommen. Noch offen: [Termin eintragen]')).toBeVisible();
    await designPruefung(page, info, 'email-ki-antwort-uebernommen');

    await page.getByRole('button', { name: /E-Mail senden/ }).click();
    const frage = page.getByRole('dialog', { name: 'Da fehlt noch etwas' });
    await expect(frage).toContainText('[Termin eintragen]');
    await designPruefung(page, info, 'email-ki-antwort-luecke');
    // Die Lücke ist danach markiert: einfach losschreiben.
    await frage.getByRole('button', { name: 'Lücke ausfüllen' }).click();
    await page.keyboard.type('Freitag');
    await expect(editor).toContainText('schicken wir Ihnen bis Freitag.');
    await page.getByRole('button', { name: /E-Mail senden/ }).click();
    await expect.poll(() => stub.gesendet.length).toBe(1);
    expect(stub.gesendet[0].pfad).toBe('/api/emails/701/reply');
    expect(JSON.stringify(stub.gesendet[0].dto)).toContain('bis Freitag.');
});
