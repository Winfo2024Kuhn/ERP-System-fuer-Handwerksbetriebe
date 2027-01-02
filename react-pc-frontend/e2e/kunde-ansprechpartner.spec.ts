import type { Locator, Page, Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { spacelosesWort } from './hilfen/testdaten';
import { KEIN_SKONTO } from './hilfen/skonto';

/**
 * Reiter „Ansprechpartner“ in der Kundenakte: anlegen, Hauptansprechpartner
 * wechseln, löschen (ein Ablauf) und das Layout mit 30 bzw. 0 Personen.
 * Die Bausteine teilt sich die Kundenakte mit dem Lieferanten; was dort schon
 * geprüft ist (Pflichtfelder, Bearbeiten), steht in lieferant-ansprechpartner.spec.ts.
 * /api ist gestubbt, nur Dummy-Daten (DSGVO).
 */

const KUNDE_ID = 7;
const BASIS = `/api/kunden/${KUNDE_ID}/ansprechpartner`;

interface Person {
    id: number;
    anrede: string | null;
    vorname: string | null;
    nachname: string;
    aufgabe: string | null;
    telefon: string | null;
    mobiltelefon: string | null;
    email: string | null;
    notiz: string | null;
    geburtstag: string | null;
    hauptansprechpartner: boolean;
}

const leer = { anrede: null, vorname: null, aufgabe: null, telefon: null, mobiltelefon: null, email: null, notiz: null, geburtstag: null };
const MAX: Person = {
    ...leer, id: 1, anrede: 'HERR', vorname: 'Max', nachname: 'Mustermann', aufgabe: 'Bauleitung',
    mobiltelefon: '0171 1234567', email: 'max@musterbau.example', geburtstag: '1980-12-17', hauptansprechpartner: true,
};

const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });

/** Stubbt die Kundenakte; die Personen leben im Speicher, der Name im Kopf kommt wie beim Server vom Haupt. */
async function stubbeKunde(page: Page, start: Person[]) {
    let personen = [...start];
    let naechsteId = 100;
    await page.route('**/api/**', (route) => {
        const anfrage = route.request();
        const pfad = new URL(anfrage.url()).pathname;
        const methode = anfrage.method();
        if (pfad === '/api/firma/skonto') return json(route, KEIN_SKONTO);
        if (pfad === '/api/auth/me') {
            return json(route, { id: 1, username: 'max.buero', displayName: 'Max Büro', active: true, roles: ['USER'], admin: false, requiresInitialSetup: false });
        }
        if (pfad === '/api/notifications/summary') return json(route, { totalCount: 0, categories: [], recentItems: [] });
        if (pfad === '/api/telefon/berechtigung') return json(route, { darfTelefonSehen: false });
        if (pfad === '/api/kunden') return json(route, { kunden: [], gesamt: 0 });
        if (pfad === `/api/kunden/${KUNDE_ID}`) {
            const haupt = personen.find(p => p.hauptansprechpartner);
            return json(route, {
                id: KUNDE_ID, kundennummer: 'K-1007', name: 'Musterbau GmbH', strasse: 'Musterweg 1', plz: '12345', ort: 'Musterstadt',
                ansprechspartner: haupt ? [haupt.vorname, haupt.nachname].filter(Boolean).join(' ') : null,
                ansprechpartnerAnzahl: personen.length, zahlungsziel: 8, kundenEmails: ['info@musterbau.example'],
                statistik: { projektAnzahl: 0, anfrageAnzahl: 0, emailAdresseAnzahl: 1, gesamtUmsatz: 0, gesamtErgebnis: 0 },
                emailAnzahl: 0, projekte: [], anfragen: [], geschaeftsdokumente: [], notizen: [],
            });
        }
        if (pfad === BASIS && methode === 'GET') return json(route, personen);
        if (pfad === BASIS && methode === 'POST') {
            const neu = { ...(anfrage.postDataJSON() as Omit<Person, 'id'>), id: naechsteId++, hauptansprechpartner: personen.length === 0 };
            personen.push(neu);
            return json(route, neu, 201);
        }
        const einzel = pfad.match(new RegExp(`^${BASIS}/(\\d+)(/haupt)?$`));
        if (einzel?.[2] && methode === 'PUT') {
            personen = personen.map(p => ({ ...p, hauptansprechpartner: p.id === Number(einzel[1]) }))
                .sort((a, b) => Number(b.hauptansprechpartner) - Number(a.hauptansprechpartner));
            return json(route, personen);
        }
        if (einzel && methode === 'DELETE') {
            personen = personen.filter(p => p.id !== Number(einzel[1]));
            return route.fulfill({ status: 204 });
        }
        return json(route, []);
    });
}

/** Lage und Größe eines sichtbaren Elements. */
async function kasten(element: Locator) {
    const box = await element.boundingBox();
    if (!box) throw new Error('Element ist nicht sichtbar');
    return box;
}

const reiter = (page: Page) => page.getByTestId('kunde-reiterleiste').getByRole('button', { name: /Ansprechpartner/ });

test('Kunde: Ansprechpartner hinzufügen, Hauptansprechpartner wechseln und löschen', async ({ page }, testInfo) => {
    await stubbeKunde(page, [MAX]);
    await page.goto(`/kunden?kundeId=${KUNDE_ID}`);
    await expect(reiter(page)).toHaveText(/Ansprechpartner\s*1/);
    await reiter(page).click();
    const max = page.getByRole('listitem', { name: 'Herr Max Mustermann' });
    await expect(max).toContainText('Hauptansprechpartner');
    await expect(max).toContainText('Geburtstag: 17. Dezember');

    await page.getByRole('button', { name: 'Mehr zu: Ansprechpartner' }).click();
    await expect(page.getByRole('dialog', { name: 'Ansprechpartner' })).toBeVisible();
    await designPruefung(page, testInfo, 'kunde-ansprechpartner-info', { strengePruefungen: false });
    await page.keyboard.press('Escape');

    await page.getByRole('button', { name: 'Ansprechpartner hinzufügen' }).click();
    const dialog = page.getByRole('dialog', { name: 'Ansprechpartner hinzufügen' });
    await dialog.getByLabel('Vorname').fill('Erika');
    await dialog.getByLabel('Nachname *').fill('Musterfrau');
    await dialog.getByLabel('E-Mail').fill('erika@musterbau.example');
    // Anrede, Vorname und Nachname stehen auf einer Linie und sind gleich hoch.
    const [anrede, vorname, nachname] = await Promise.all(
        ['Anrede', 'Vorname', 'Nachname *'].map(name => kasten(dialog.getByLabel(name, { exact: true }))));
    for (const feld of [vorname, nachname]) {
        expect(Math.abs(feld.y - anrede.y)).toBeLessThan(1);
        expect(Math.abs(feld.height - anrede.height)).toBeLessThan(1);
    }
    await designPruefung(page, testInfo, 'kunde-ansprechpartner-dialog', { strengePruefungen: false });
    await dialog.getByRole('button', { name: 'Speichern' }).click();
    await expect(dialog).toBeHidden();
    const erika = page.getByRole('listitem', { name: 'Erika Musterfrau' });
    await expect(erika).toBeVisible();
    await expect(reiter(page)).toHaveText(/Ansprechpartner\s*2/);

    // Der Name im Kopf und in der Kontaktspalte folgt dem Haupt sofort.
    await expect(page.getByText('Max Mustermann', { exact: true })).toHaveCount(2);
    await erika.getByRole('button', { name: 'Erika Musterfrau als Hauptansprechpartner festlegen' }).click();
    await expect(page.getByText('Erika Musterfrau ist jetzt Hauptansprechpartner.')).toBeVisible();
    await expect(erika.getByText('Hauptansprechpartner', { exact: true })).toBeVisible();
    await expect(page.getByText('Max Mustermann', { exact: true })).toHaveCount(0);
    await designPruefung(page, testInfo, 'kunde-ansprechpartner-liste', {
        primaerAktion: page.getByRole('button', { name: 'Ansprechpartner hinzufügen' }),
    });

    await erika.getByRole('button', { name: 'Erika Musterfrau löschen' }).click();
    const rueckfrage = page.getByRole('dialog').filter({ hasText: 'Erika Musterfrau löschen?' });
    await expect(rueckfrage).toContainText('Kundennamen');
    // Beide Knöpfe einzeilig, nebeneinander und gleich hoch (eine Zeile = 20 px + 2 × 10 px Innenabstand).
    const abbrechen = await kasten(rueckfrage.getByRole('button', { name: 'Abbrechen' }));
    const loeschen = await kasten(rueckfrage.getByRole('button', { name: 'Ansprechpartner löschen' }));
    expect(loeschen.height).toBeLessThan(45);
    expect(Math.abs(loeschen.y - abbrechen.y)).toBeLessThan(1);
    await designPruefung(page, testInfo, 'kunde-ansprechpartner-loeschen', { strengePruefungen: false });
    await rueckfrage.getByRole('button', { name: 'Ansprechpartner löschen' }).click();
    await expect(erika).toBeHidden();
    await expect(reiter(page)).toHaveText(/Ansprechpartner\s*1/);
});

test('Kunde: 30 Ansprechpartner mit sehr langen Namen und Leer-Zustand', async ({ page }, testInfo) => {
    await stubbeKunde(page, Array.from({ length: 30 }, (_, i) => ({
        ...leer, id: i + 1, anrede: i % 2 ? 'FRAU' : 'HERR',
        vorname: i === 0 ? spacelosesWort(60, 'Vorname') : 'Max',
        nachname: i === 0 ? spacelosesWort(80, 'Nachname') : `Mustermann ${String(i + 1).padStart(2, '0')}`,
        aufgabe: i === 0 ? spacelosesWort(100, 'Aufgabe') : 'Bauleitung Region Nord und Süd',
        telefon: '0511 1234567-12', mobiltelefon: '0171 1234567',
        email: i === 0 ? `${spacelosesWort(60, 'adresse')}@musterbau.example` : 'max@musterbau.example',
        hauptansprechpartner: i === 0,
    })));
    await page.goto(`/kunden?kundeId=${KUNDE_ID}&tab=ansprechpartner`);
    await expect(page.getByRole('listitem')).toHaveCount(30);
    await designPruefung(page, testInfo, 'kunde-ansprechpartner-30-lang', {
        primaerAktion: page.getByRole('button', { name: 'Ansprechpartner hinzufügen' }),
    });

    await page.unrouteAll({ behavior: 'ignoreErrors' });
    await stubbeKunde(page, []);
    await page.reload();
    await expect(page.getByText('Noch keine Ansprechpartner.')).toBeVisible();
    await expect(reiter(page)).toHaveText(/Ansprechpartner\s*0/);
    await designPruefung(page, testInfo, 'kunde-ansprechpartner-leer', {
        primaerAktion: page.getByRole('button', { name: 'Ansprechpartner hinzufügen' }),
    });
});
