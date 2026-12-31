import type { Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { DUMMY_NACHKALKULATION } from './hilfen/projektStub';
import { designPruefung } from './hilfen/design';
import { KEINE_ZEUGNISSE, PIXEL_PNG } from './hilfen/api';

/**
 * Projekt-Dateien: Hochladen in "Diverse Dokumente" geht direkt, wie in jeder
 * anderen Gruppe. Früher kam hier ein Zwischendialog "Lieferant zuweisen". Er
 * stürzte ab (GET /api/lieferanten liefert eine Seite, kein Array) und die
 * Zuordnung hatte ohnehin keine sichtbare Wirkung -- deshalb ist er entfallen.
 *
 * Nur Dummy-Daten (DSGVO).
 */

const PROJEKT_ID = 5;

const DUMMY_PROJEKT = {
    id: PROJEKT_ID,
    bauvorhaben: 'Treppengeländer Musterstraße',
    kunde: 'Max Mustermann',
    kundenId: 3,
    kundennummer: 'K-1003',
    auftragsnummer: 'A-2026-0005',
    anlegedatum: '2026-01-15',
    bruttoPreis: 12500, nettoPreis: 10504.2,
    bezahlt: false,
    abgeschlossen: false,
    kundenEmails: [],
    materialkosten: [],
    artikel: [],
    produktkategorien: [],
    zeiten: [],
    emails: [],
};

const HOCHGELADEN = {
    id: 41,
    originalDateiname: 'lieferschein-muster.pdf',
    dateityp: 'application/pdf',
    url: '/api/dokumente/41',
    dokumentGruppe: 'DIVERSE_DOKUMENTE',
    uploadDatum: '2026-10-11',
};

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

interface Mitschrift {
    /** Wert des Headers X-Lieferant-Id je Upload (null = ohne). */
    lieferantIds: (string | null)[];
    gruppen: (string | null)[];
    lieferantenAbrufe: number;
}

async function stubbeProjektApi(page: Page, vorhanden: object[] = []): Promise<Mitschrift> {
    const mitschrift: Mitschrift = { lieferantIds: [], gruppen: [], lieferantenAbrufe: 0 };
    const gespeichert: object[] = [...vorhanden];
    await page.route('**/api/**', (route) => {
        const request = route.request();
        const url = new URL(request.url());
        const pfad = url.pathname;
        const methode = request.method();

        if (pfad.startsWith('/api/werkstoffzeugnisse/projekt/')) return json(route, KEINE_ZEUGNISSE);
        if (pfad === '/api/auth/me') {
            return json(route, {
                id: 1, username: 'max.mustermann', displayName: 'Max Mustermann',
                active: true, roles: ['USER'], admin: false, requiresInitialSetup: false,
            });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (/^\/api\/last-accessed\/PROJEKT(\/\d+)?$/.test(pfad)) {
            if (methode === 'POST') return route.fulfill({ status: 204, body: '' });
            return json(route, {});
        }
        if (pfad === '/api/projekte' && methode === 'GET') return json(route, { projekte: [], gesamt: 0 });
        if (pfad === '/api/projekte/freigabe-status') return json(route, {});
        if (pfad === `/api/projekte/${PROJEKT_ID}/nachkalkulation`) return json(route, DUMMY_NACHKALKULATION);
        if (pfad === `/api/projekte/${PROJEKT_ID}`) return json(route, DUMMY_PROJEKT);
        if (pfad === `/api/projekte/${PROJEKT_ID}/dokumente`) {
            if (methode === 'POST') {
                mitschrift.lieferantIds.push(request.headers()['x-lieferant-id'] ?? null);
                mitschrift.gruppen.push(url.searchParams.get('gruppe'));
                gespeichert.push(HOCHGELADEN);
                return json(route, [HOCHGELADEN]);
            }
            return json(route, gespeichert);
        }
        if (pfad.startsWith('/api/dokumente/')) {
            if (pfad.endsWith('.png') || pfad === '/api/dokumente/42') {
                return route.fulfill({ status: 200, contentType: 'image/png', body: Buffer.from(PIXEL_PNG.split(',')[1], 'base64') });
            }
            return route.fulfill({ status: 200, contentType: 'application/octet-stream', body: Buffer.from('dummy') });
        }
        if (pfad === '/api/ausgangs-dokumente/freigabe-status') return json(route, {});
        if (pfad.startsWith('/api/lieferanten')) {
            mitschrift.lieferantenAbrufe++;
            return json(route, { lieferanten: [], gesamt: 0, seite: 0, seitenGroesse: 50 });
        }
        return json(route, []);
    });
    return mitschrift;
}

test.describe('Projekt-Dateien: Hochladen in "Diverse Dokumente"', () => {
    test('lädt direkt hoch, ohne Zwischendialog und ohne Lieferantenliste', async ({ page }, testInfo) => {
        const mitschrift = await stubbeProjektApi(page);

        await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=dokumente`);
        const gruppe = page.getByRole('button', { name: /Diverse Dokumente/ });
        await gruppe.click();
        await page.locator('input[type=file]').last().setInputFiles({
            name: 'lieferschein-muster.pdf',
            mimeType: 'application/pdf',
            buffer: Buffer.from('%PDF-1.4 dummy'),
        });

        // Die Datei landet sofort in ihrer Gruppe -- kein Dialog dazwischen.
        await expect(page.getByRole('button', { name: /Diverse Dokumente\s*\(1\)/ })).toBeVisible();
        await expect(page.getByText('lieferschein-muster.pdf')).toBeVisible();
        await expect(page.getByRole('dialog')).toHaveCount(0);
        await expect(page.getByText('Lieferant zuweisen')).toHaveCount(0);

        expect(mitschrift.gruppen).toEqual(['DIVERSE_DOKUMENTE']);
        expect(mitschrift.lieferantIds).toEqual([null]);
        expect(mitschrift.lieferantenAbrufe).toBe(0);

        // "Diverse Dokumente" ist die unterste Gruppe: ihr Inhalt klappt unter den
        // Bildrand auf. Sichtbar ohne Scrollen muss das Ergebnis sein (Zähler "(1)").
        const gruppeMitDatei = page.getByRole('button', { name: /Diverse Dokumente\s*\(1\)/ });
        await designPruefung(page, testInfo, 'dokument-upload-diverse-direkt', { primaerAktion: gruppeMitDatei });

        const weitere = page.getByText('Weitere Dateien hinzufügen');
        await weitere.scrollIntoViewIfNeeded();
        await designPruefung(page, testInfo, 'dokument-upload-diverse-karte', { primaerAktion: weitere });
    });

    test('Vorschau: PDF, Bild und andere Dateien öffnen in den gemeinsamen Fenstern, Escape schließt', async ({ page }, testInfo) => {
        await stubbeProjektApi(page, [
            { ...HOCHGELADEN, id: 41, originalDateiname: 'Aufmass-Mustermann.pdf', url: '/api/dokumente/41' },
            { id: 42, originalDateiname: 'Gelaender-vorher.png', dateityp: 'image/png', url: '/api/dokumente/42', dokumentGruppe: 'BILDER' },
            { id: 43, originalDateiname: 'Angebot-Muster.docx', url: '/api/dokumente/43', dokumentGruppe: 'DIVERSE_DOKUMENTE' },
            { id: 44, originalDateiname: 'Stueckliste.xlsx', url: '/api/dokumente/44', dokumentGruppe: 'DIVERSE_DOKUMENTE' },
        ]);
        await page.goto(`/projekte?projektId=${PROJEKT_ID}&tab=dokumente`);
        await page.getByRole('button', { name: /Diverse Dokumente\s*\(3\)/ }).click();
        await page.getByRole('button', { name: /Bilder\s*\(1\)/ }).click();

        const oeffne = async (name: string) => {
            await page.getByText(name, { exact: true }).locator('xpath=..').locator('.aspect-square').hover();
            await page.getByRole('button', { name: `${name} öffnen` }).click();
        };

        // PDF: DocumentPreviewModal mit Namen und Herunterladen
        await oeffne('Aufmass-Mustermann.pdf');
        const pdf = page.getByRole('dialog', { name: 'Aufmass-Mustermann.pdf' });
        await expect(pdf).toBeVisible();
        await expect(pdf.getByRole('button', { name: /Herunterladen/ }).or(pdf.getByTitle('Herunterladen')).first()).toBeVisible();
        await designPruefung(page, testInfo, 'dokument-vorschau-pdf');
        await page.keyboard.press('Escape');
        await expect(pdf).toHaveCount(0);

        // Bild: ImageViewer, auch in neuem Tab zu öffnen
        await oeffne('Gelaender-vorher.png');
        const bild = page.getByRole('dialog', { name: 'Gelaender-vorher.png' });
        await expect(bild).toBeVisible();
        await expect(bild.getByRole('link', { name: 'In neuem Tab öffnen' })).toHaveAttribute('href', '/api/dokumente/42');
        await designPruefung(page, testInfo, 'dokument-vorschau-bild');
        await page.keyboard.press('Escape');
        await expect(bild).toHaveCount(0);

        // Andere Datei: kleiner Dialog mit Herunterladen und In neuem Tab öffnen
        await oeffne('Angebot-Muster.docx');
        const sonstige = page.getByRole('dialog', { name: 'Angebot-Muster.docx' });
        await expect(sonstige).toContainText('Diese Datei kann nicht direkt angezeigt werden.');
        await expect(sonstige.getByRole('button', { name: 'Herunterladen' })).toBeVisible();
        await expect(sonstige.getByRole('button', { name: 'In neuem Tab öffnen' })).toBeVisible();
        await designPruefung(page, testInfo, 'dokument-vorschau-sonstige', { primaerAktion: sonstige.getByRole('button', { name: 'Herunterladen' }) });
        await page.keyboard.press('Escape');
        await expect(sonstige).toHaveCount(0);

        // Excel ohne Netzwerkpfad: kein Fenster, sondern Download
        const download = page.waitForRequest(req => req.url().includes('/api/dokumente/44?download=true'));
        await oeffne('Stueckliste.xlsx');
        await download;
        await expect(page.getByRole('dialog')).toHaveCount(0);
    });
});
