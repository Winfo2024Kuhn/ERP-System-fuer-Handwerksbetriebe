import { test, expect } from './hilfen/test';
import { keinHorizontalerUeberlauf, uebergaengeAusklingenLassen } from './hilfen/design';
import { oeffneDokumentEditor, stubbeDokumentEditorApi } from './hilfen/dokument-editor';
import { kopfAktion } from './hilfen/kopfleiste';
import { erwarteEineZeile, rueckgaengigImKopf } from './hilfen/mailFeld';
import { json } from './hilfen/postfaecher';

/**
 * Angebots-Mail aus der Vorlage: „Text verbessern“ sieht und ändert nur, was der Nutzer dazugeschrieben
 * hat. Die Vorlage samt Kasten zum Online-Annehmen bleibt im Browser und steht. Nur Dummy-Daten (DSGVO).
 */

const VORLAGE = '<p>Sehr geehrter Herr Mustermann,</p><p>im Anhang finden Sie unser Angebot.<br>Bei Fragen rufen Sie gern an.</p>'
    + '<div style="margin:24px 0;padding:16px 18px;border-left:3px solid #500010;background:#fafafa"><p>Sie können das Angebot online annehmen.</p>'
    + '<table role="presentation"><tbody><tr><td><a href="https://example.org/annehmen">Jetzt ansehen und annehmen</a></td></tr></tbody></table></div>'
    + '<p><strong>Bauvorhaben:</strong> <span style="color:#C00000">Dachsanierung</span></p>';

test('Angebots-Mail: nur der eigene Satz geht an die KI, die Vorlage bleibt gleich, „Rückgängig“ holt ihn zurück', async ({ page }, info) => {
    await stubbeDokumentEditorApi(page, { dokument: { typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0002' } });
    await page.route('**/api/dokument-generator/pdf', route => route.fulfill({ status: 200, contentType: 'application/pdf', body: Buffer.from('%PDF-1.4\n%%EOF') }));
    await page.route('**/api/email/template', route => json(route, { subject: 'Angebot', body: VORLAGE }));
    await page.route('**/api/ausgangs-dokumente/1/pdf-speichern', route => json(route, { dateiname: 'abc.pdf' }));
    const anfragen: { body: string; context: string | null }[] = [];
    await page.route('**/api/email/beautify', route => {
        anfragen.push(route.request().postDataJSON() as { body: string; context: string | null });
        return json(route, { body: '<div data-fest="1"></div><p>Wir können am Dienstag anfangen.</p><div data-fest="2"></div>', fehlendePunkte: [] });
    });
    await oeffneDokumentEditor(page);
    await kopfAktion(page, 'Versenden', /Per E-Mail senden/);
    await page.getByRole('dialog', { name: /online annehmen können/ }).getByRole('button', { name: /Nein, nur das PDF schicken/ }).click();

    const editor = page.getByRole('textbox', { name: 'Nachricht' });
    await expect(editor).toContainText('Bei Fragen rufen Sie gern an.');
    // Der Kasten mit Rand ist kein Zitat: Es gibt nichts zu beantworten.
    await expect(page.getByRole('button', { name: 'Antwort schreiben', exact: true })).toHaveCount(0);

    // Echt getippt: Enter am Ende einer Vorlagenzeile kopiert im Browser deren Marke mit.
    await editor.getByText('Bei Fragen rufen Sie gern an.').click();
    await page.keyboard.press('End');
    await page.keyboard.press('Enter');
    await page.keyboard.type('könen dienstag anfangen');
    const vorlagenzeilen = () => editor.evaluate(e => [...e.querySelectorAll('p, div')].map(z => z.outerHTML).filter(z => !/ienstag/.test(z)));
    const vorher = await vorlagenzeilen();

    await page.getByRole('button', { name: 'Text verbessern', exact: true }).click();
    await page.getByRole('menuitem', { name: /Nur Rechtschreibung/ }).click();
    await expect(editor).toContainText('Wir können am Dienstag anfangen.');
    expect(anfragen).toEqual([expect.objectContaining({
        body: '<div data-fest="1"></div><p>könen dienstag anfangen</p><div data-fest="2"></div>', context: null,
    })]);
    expect(await vorlagenzeilen()).toEqual(vorher);
    await expect(page.getByText('Text verbessert.')).toBeVisible();
    // Ohne keineUeberschneidungen: Das Mail-Fenster hat kein role="dialog", die Seite dahinter zählte sonst mit.
    await uebergaengeAusklingenLassen(page);
    await page.screenshot({ path: `${info.project.outputDir}/design/email-ki-vorlage-verbessert--${info.project.name}.png` });
    await keinHorizontalerUeberlauf(page);

    await expect(rueckgaengigImKopf(page)).toBeVisible();
    await erwarteEineZeile(page);

    await page.locator('[data-pc-toasts]').getByRole('button', { name: 'Rückgängig' }).click();
    await expect(editor).toContainText('könen dienstag anfangen');
    await expect(editor).not.toContainText('Wir können am Dienstag anfangen.');
});
