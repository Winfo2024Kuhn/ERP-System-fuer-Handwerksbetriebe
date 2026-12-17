import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { EINGANG, json, stubbeEmailCenter } from './hilfen/postfaecher';

/**
 * E-Mail-Center: Inline-Anhänge erscheinen als normale Anhänge.
 * Anlass: Eine Handy-Mail mit 5 Fotos (Content-Disposition inline) zeigte in der Liste
 * die Büroklammer mit „5“, in der geöffneten Mail aber keinen Anhang.
 * Nur Dummy-Daten, /api gestubbt.
 */

const PNG = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64');

const FOTOS = [1, 2, 3, 4, 5].map(nr => ({
    id: 800 + nr, originalFilename: `IMG_00${nr}.jpg`, mimeType: 'image/jpeg', fileSize: 1.2 * 1024 * 1024,
    sizeBytes: 1.2 * 1024 * 1024, contentId: `<foto${nr}@handy.example>`, inline: true,
}));

const HANDY_MAIL = {
    ...EINGANG, subject: 'Fotos vom Geländer', htmlBody: '<p>Hallo, anbei die Fotos vom alten Geländer. Gruß Erika Musterfrau</p>',
    attachments: FOTOS,
};

test('Handy-Mail mit 5 Inline-Fotos: Liste und geöffnete Mail zeigen dieselben 5 Anhänge', async ({ page }, info) => {
    await stubbeEmailCenter(page);
    // Später angemeldete Routen gehen vor.
    await page.route(/\/api\/emails\/inbox(\?.*)?$/, route => json(route, [HANDY_MAIL]));
    await page.route('**/api/emails/701', route => json(route, HANDY_MAIL));
    await page.route('**/api/emails/701/thread', route => json(route, { rootEmailId: 701, focusedEmailId: 701, emails: [HANDY_MAIL] }));
    await page.route('**/api/emails/701/attachments/*', route => route.fulfill({ status: 200, contentType: 'image/png', body: PNG }));

    await page.goto('/emails/inbox/701');
    await expect(page.getByRole('heading', { name: 'Fotos vom Geländer' })).toBeVisible();

    // Büroklammer in der Liste zählt alle 5, die geöffnete Mail zeigt alle 5.
    await expect(page.getByTestId('email-listenzeile').filter({ hasText: 'Fotos vom Geländer' })).toContainText('5');
    const verlauf = page.getByTestId('email-verlauf');
    await expect(verlauf.getByText('5 Anhänge')).toBeVisible();
    for (const foto of FOTOS) await expect(verlauf.getByRole('button', { name: new RegExp(foto.originalFilename) })).toBeVisible();
    await designPruefung(page, info, 'inline-anhaenge-geoeffnet');

    await page.getByRole('button', { name: 'Weitere E-Mail-Aktionen' }).click();
    await expect(page.getByRole('menuitem', { name: 'Alle Anhänge herunterladen' })).toHaveAttribute('href', '/api/emails/701/attachments/download-all');
    await page.keyboard.press('Escape');

    // Bildvorschau blättert durch alle 5 Fotos.
    await verlauf.getByRole('button', { name: /IMG_003\.jpg/ }).click();
    const vorschau = page.getByRole('dialog', { name: 'IMG_003.jpg' });
    await expect(vorschau).toContainText('3 / 5');
    await designPruefung(page, info, 'inline-anhaenge-vorschau');
});
