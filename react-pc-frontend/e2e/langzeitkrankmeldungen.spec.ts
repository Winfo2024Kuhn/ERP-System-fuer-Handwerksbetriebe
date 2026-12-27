import type { Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { stubbeZeiterfassungSichtbarkeit } from './hilfen/api';
import { designPruefung, keinHorizontalerUeberlauf } from './hilfen/design';

/**
 * Task 15 (Abschnitt 5) aus
 * docs/superpowers/plans/2026-09-08-langzeitkrankmeldung.md: End-to-End-Ablauf
 * fuer die neue Desktop-Seite "Lange Krankheit".
 *
 * Geprueft wird genau der geaenderte Ablauf: die Seite ueber den Menuepunkt
 * "Lange Krankheit" erreichen (Auffindbarkeit, Frage 5 der Design-Pruefung),
 * eine Karte aufklappen und die Phasen-Zeitleiste sehen, sowie ein
 * Umbruch-Sicherheitsnetz fuer einen langen Nachnamen OHNE Bindestrich (siehe
 * .claude/skills/loese-problem/references/kriterien.md: Bindestriche sind
 * selbst Umbruchpunkte und wuerden einen echten Ueberlauf verdecken).
 *
 * Nachbesserung Abschnitt 5:
 *   - Befund 1 (BLOCKER): Stundenwerte muessen mit deutschem Komma
 *     erscheinen -- PHASE_WIEDEREINGLIEDERUNG unten traegt bewusst eine
 *     halbe Stunde (4.5), damit ein Ruecksprung auf den englischen Punkt
 *     hier sichtbar rot wuerde.
 *   - Befund 2 (BLOCKER): mindestens ein designPruefung(...)-Aufruf mit
 *     Screenshot -- Vorbild e2e/anfrage-layout.spec.ts:243/:381.
 *   - Befund 3 (BLOCKER-nah): der neue Knopf "Doch noch krank" (erscheint
 *     nur bei status === 'BEENDET', ruft PUT .../oeffnen) und sein
 *     Konfliktverhalten bei 409.
 *
 * /api vollstaendig gestubbt (kein Backend), nur Fantasienamen (DSGVO).
 * blockiereFremdeNetzwerkzugriffe laeuft automatisch ueber e2e/hilfen/test.ts.
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

const AUTH_ME = {
    id: 1, username: 'max.mustermann', displayName: 'Max Mustermann',
    active: true, roles: ['ADMIN'], admin: true, requiresInitialSetup: false,
};
const AUTH_ME_OHNE_ADMIN = { ...AUTH_ME, roles: ['USER'], admin: false };
/** Alle Beispieldaten passen zu diesem Tag. */
const HEUTE = '2026-03-30T12:00:00';
const NOTIFICATIONS_LEER = { totalCount: 0, categories: [], recentItems: [] };

const PHASE_LOHNFORTZAHLUNG = {
    id: 100,
    typ: 'LOHNFORTZAHLUNG',
    label: 'Lohnfortzahlung durch den Betrieb',
    vonDatum: '2026-03-01',
    bisDatum: '2026-04-11',
    stundenProTag: null,
};

const MELDUNG_KURZ = {
    id: 1,
    mitarbeiterId: 10,
    mitarbeiterName: 'Mustermann, Max',
    beginn: '2026-03-01',
    ende: null,
    status: 'LAUFEND',
    statusLabel: 'Läuft noch',
    lohnfortzahlungBis: '2026-04-11',
    notiz: null,
    version: 3,
    umstellungFaellig: false,
    aktuellePhaseTyp: 'LOHNFORTZAHLUNG',
    aktuellePhaseLabel: 'Lohnfortzahlung durch den Betrieb',
    restTageLohnfortzahlung: 12,
    heuteGeplanteStunden: null,
    geplanteRueckkehr: '2026-05-01',
    phasen: [PHASE_LOHNFORTZAHLUNG],
    krankheitstageBis: '2026-03-30',
    bemFaellig: false,
    bemAngebotenAm: null as string | null,
    attestBestaetigtAm: null as string | null,
    urlaubInKrankheit: null as { tage: number; von: string; bis: string } | null,
    hinweise: [] as string[],
};

// Langer, zusammengesetzter Nachname OHNE Bindestrich -- ein Bindestrich waere
// selbst ein Umbruchpunkt und wuerde einen echten Ueberlauf verdecken
// (kriterien.md, bei 1440px gemessen: 0px Ueberstand mit Bindestrich,
// 272px ohne).
const LANGER_NACHNAME = 'Musterfrauwinterkoetterbergschmidt';

const MELDUNG_LANGER_NAME = {
    ...MELDUNG_KURZ,
    id: 2,
    mitarbeiterId: 11,
    mitarbeiterName: `${LANGER_NACHNAME}, Erika`,
    beginn: '2026-02-01',
    lohnfortzahlungBis: '2026-03-14',
    // So antwortet der Server nach Tag 42 ohne Folgephase: keine aktuelle Phase.
    umstellungFaellig: true,
    aktuellePhaseTyp: null,
    aktuellePhaseLabel: null,
    restTageLohnfortzahlung: -16,
    geplanteRueckkehr: null,
    phasen: [{ ...PHASE_LOHNFORTZAHLUNG, id: 102, vonDatum: '2026-02-01', bisDatum: '2026-03-14' }],
};

// Alle drei Abschnitte. Die halbe Stunde (4.5) deckt den Rücksprung auf den
// englischen Dezimalpunkt auf („4.5 Std.“ statt „4,5 Std.“).
const MELDUNG_STUFENPLAN = {
    ...MELDUNG_KURZ,
    id: 4,
    mitarbeiterId: 13,
    mitarbeiterName: 'Beispiel, Petra',
    beginn: '2026-01-12',
    lohnfortzahlungBis: '2026-02-22',
    aktuellePhaseTyp: 'WIEDEREINGLIEDERUNG',
    aktuellePhaseLabel: 'Wiedereingliederung',
    restTageLohnfortzahlung: -36,
    heuteGeplanteStunden: 4.5,
    geplanteRueckkehr: null,
    phasen: [
        { ...PHASE_LOHNFORTZAHLUNG, id: 103, vonDatum: '2026-01-12', bisDatum: '2026-02-22' },
        { id: 104, typ: 'KRANKENGELD', label: 'Krankengeld der Krankenkasse', vonDatum: '2026-02-23', bisDatum: '2026-03-22', stundenProTag: null },
        { id: 105, typ: 'WIEDEREINGLIEDERUNG', label: 'Wiedereingliederung', vonDatum: '2026-03-23', bisDatum: null, stundenProTag: 4.5 },
    ],
};

// Befund 3: eine abgeschlossene Meldung ohne aktuelle Phase (Befund 4:
// aktuellePhaseTyp null statt eines PhasenTyp-Werts) -- genau der Fall, fuer
// den "Doch noch krank" erscheinen muss.
const MELDUNG_BEENDET = {
    ...MELDUNG_KURZ,
    id: 3,
    mitarbeiterId: 12,
    mitarbeiterName: 'Beispiel, Klaus',
    status: 'BEENDET',
    statusLabel: 'Abgeschlossen',
    version: 5,
    aktuellePhaseTyp: null,
    aktuellePhaseLabel: null,
    ende: '2026-03-20',
    geplanteRueckkehr: null,
    phasen: [{ ...PHASE_LOHNFORTZAHLUNG, bisDatum: '2026-03-20' }],
};

async function stubApi(page: import('@playwright/test').Page, ich = AUTH_ME) {
    await page.clock.setFixedTime(new Date(HEUTE));
    await page.route('**/api/auth/me', (route) => json(route, ich));
    await page.route('**/api/notifications/summary', (route) => json(route, NOTIFICATIONS_LEER));
    await page.route('**/api/mitarbeiter', (route) =>
        json(route, [{ id: 10, vorname: 'Max', nachname: 'Mustermann', aktiv: true }]));
    await page.route('**/api/langzeitkrankmeldungen/vorschlaege', (route) => json(route, []));
    await page.route('**/api/zeitverwaltung/zeitkonten', (route) => json(route, []));
    await page.route('**/api/langzeitkrankmeldungen/1', (route) =>
        json(route, { ...MELDUNG_KURZ, stufenplanTage: [] }));
    await page.route('**/api/langzeitkrankmeldungen/2', (route) =>
        json(route, { ...MELDUNG_LANGER_NAME, stufenplanTage: [] }));
    await page.route('**/api/langzeitkrankmeldungen/3', (route) =>
        json(route, { ...MELDUNG_BEENDET, stufenplanTage: [] }));
    await page.route('**/api/langzeitkrankmeldungen/4', (route) =>
        json(route, { ...MELDUNG_STUFENPLAN, stufenplanTage: [] }));
    await page.route('**/api/langzeitkrankmeldungen?status=**', (route) =>
        json(route, [MELDUNG_KURZ, MELDUNG_LANGER_NAME, MELDUNG_BEENDET, MELDUNG_STUFENPLAN]));
}

test('Lange Krankheit ueber das Menue erreichen, Karte aufklappen und die Zeitleiste sehen', async ({ page }, testInfo) => {
    await stubApi(page);
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/projekte');

    // Auffindbarkeit: ueber das Menue erreichen, nicht direkt per URL
    // (Task 15, Design-Frage 5).
    await page.getByRole('button', { name: 'Zeiterfassung', exact: true }).click();
    await page.getByRole('link', { name: 'Lange Krankheit' }).click();

    await expect(page.getByRole('heading', { name: 'LANGE KRANKHEIT' })).toBeVisible();
    await expect(page.getByText('Mustermann, Max')).toBeVisible();
    // „Jetzt dran“ in beiden Varianten: nichts zu tun und umstellen.
    await expect(page.getByText('Nichts zu tun. Der Betrieb zahlt noch bis 11.04.2026 Lohn.')).toBeVisible();
    await expect(page.getByText(/Der Betrieb hat bis 14\.03\.2026 Lohn gezahlt/)).toBeVisible();
    const karte = page.locator('[data-meldung-id="2"]');
    await expect(karte.getByText('Lohnfortzahlung vorbei')).toBeVisible();
    // Nur dort, wo wirklich umgestellt werden muss.
    await expect(page.getByRole('button', { name: 'Auf Krankengeld umstellen' })).toHaveCount(1);
    await expect(page.getByRole('button', { name: 'Neue lange Krankheit' })).toBeInViewport();
    await designPruefung(page, testInfo, 'lange-krankheit-liste', {
        primaerAktion: karte.getByRole('button', { name: 'Auf Krankengeld umstellen' }),
    });

    // Alle Abschnitte in der Zeitleiste.
    const stufenplan = page.locator('[data-meldung-id="4"]');
    await stufenplan.getByRole('button', { name: 'Details anzeigen' }).click();
    await expect(stufenplan.getByTestId('phase-103').getByText('Lohnfortzahlung durch den Betrieb')).toBeVisible();
    await expect(stufenplan.getByTestId('phase-105').getByText('4,5 Std. pro Tag')).toBeVisible();
    await expect(stufenplan.getByText('Läuft gerade')).toBeVisible();

    // Karte mit dem langen Nachnamen aufklappen.
    await karte.getByRole('button', { name: 'Details anzeigen' }).click();
    await expect(karte.getByText('Verlauf')).toBeVisible();

    // Umbruch-Sicherheitsnetz: der lange Nachname bleibt in seinem Kasten.
    // scrollWidth/clientWidth, nicht boundingBox() (kriterien.md:
    // boundingBox() ist kein Ueberlauf-Mass fuer ein Blockelement).
    const name = karte.getByText(`${LANGER_NACHNAME}, Erika`, { exact: true });
    const masse = await name.evaluate((el) => ({ scrollWidth: el.scrollWidth, clientWidth: el.clientWidth }));
    expect(masse.scrollWidth, 'Nachname darf nicht ueber seinen Kasten hinauslaufen').toBeLessThanOrEqual(
        masse.clientWidth + 1,
    );

    // Befund 2 (Nachbesserung Abschnitt 5, BLOCKER): Design-Pruefung mit
    // Screenshot -- Vorbild e2e/anfrage-layout.spec.ts:243/:381. Deckt
    // zusaetzlich zum Umbruch-Sicherheitsnetz oben ab: kein horizontaler
    // Ueberlauf, keine ueberlappenden interaktiven Elemente, Primaeraktion
    // der aufgeklappten Karte ohne Scrollen sichtbar, kein gekuerzter Text.
    await designPruefung(page, testInfo, 'lange-krankheit-details', {
        primaerAktion: karte.getByRole('button', { name: 'Auf Krankengeld umstellen' }),
        strengePruefungen: true,
    });
});

// Befund 3 (Nachbesserung Abschnitt 5, BLOCKER-nah): sobald status !==
// 'LAUFEND' zeigte die Karte gar keinen Knopf mehr -- ein Fehlklick auf
// "Wieder voll im Einsatz" liess sich dann nur noch ueber eine neue Meldung
// mit spaeterem Beginn umgehen (verfaelscht den 42-Tage-Zaehler der
// Lohnfortzahlung). "Doch noch krank" ruft PUT .../{id}/oeffnen -- dieser
// Test deckt: Knopf NICHT bei LAUFEND, Knopf BEI BEENDET, Befund 4 (kein
// kaputtes Badge ohne aktuelle Phase), und dass ein Versionskonflikt (409)
// denselben Konfliktdialog wie ueberall sonst ausloest (useKonfliktMeldung).
test('"Doch noch krank" erscheint nur bei einer abgeschlossenen Meldung, ein Versionskonflikt zeigt den bestehenden Dialog', async ({ page }, testInfo) => {
    await stubApi(page);
    await page.route('**/api/langzeitkrankmeldungen/3/oeffnen**', (route) => {
        if (route.request().method() !== 'PUT') return route.fallback();
        return json(route, { error: 'Jemand anders hat diese Krankmeldung gerade gespeichert.' }, 409);
    });

    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/projekte');
    await page.getByRole('button', { name: 'Zeiterfassung', exact: true }).click();
    await page.getByRole('link', { name: 'Lange Krankheit' }).click();
    await expect(page.getByRole('heading', { name: 'LANGE KRANKHEIT' })).toBeVisible();

    // Laufende Meldung (id=1): kein "Doch noch krank".
    const karteLaufend = page.locator('[data-meldung-id="1"]');
    await karteLaufend.getByRole('button', { name: 'Details anzeigen' }).click();
    await expect(karteLaufend.getByText('Verlauf')).toBeVisible();
    await expect(karteLaufend.getByRole('button', { name: 'Doch noch krank' })).toHaveCount(0);

    // Abgeschlossene Meldung (id=3, status BEENDET): Knopf erscheint.
    const karteBeendet = page.locator('[data-meldung-id="3"]');
    await karteBeendet.getByRole('button', { name: 'Details anzeigen' }).click();
    const dochNochKrank = karteBeendet.getByRole('button', { name: 'Doch noch krank' });
    await expect(dochNochKrank).toBeVisible();
    // Ohne aktuelle Phase steht nur der Stand da, kein leeres Schild.
    await expect(karteBeendet.getByTestId('schilder')).toHaveText('Abgeschlossen');

    await designPruefung(page, testInfo, 'lange-krankheit-beendet', { primaerAktion: dochNochKrank });

    await dochNochKrank.click();

    // Optimistisches Sperren gilt hier wie ueberall: 409 muss den
    // bestehenden Konfliktdialog ausloesen, kein eigenes Fehlerbild.
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('heading', { name: 'Nicht gespeichert' })).toBeVisible();
    await dialog.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(dialog).toHaveCount(0);

    await keinHorizontalerUeberlauf(page);
});

// Issue #270: „Auf Krankengeld umstellen" fragt den Beginn ab, statt stumm
// „heute" zu nehmen. Vorgabe ist der Tag nach Ende der Lohnfortzahlung
// (14.03.2026 → 15.03.2026); der Server schließt die Lohnfortzahlung dann
// automatisch am Vortag -- das erklärt der Info-Knopf am Datumsfeld.
test('"Auf Krankengeld umstellen" öffnet einen Dialog mit Vorgabedatum und sendet den gewählten Beginn', async ({ page }, testInfo) => {
    await stubApi(page);
    const phasenBodies: unknown[] = [];
    await page.route('**/api/langzeitkrankmeldungen/2/phasen**', (route) => {
        if (route.request().method() !== 'POST') return route.fallback();
        phasenBodies.push(route.request().postDataJSON());
        return json(route, { id: 200, typ: 'KRANKENGELD', label: 'Krankengeld der Krankenkasse', vonDatum: '2026-03-15', bisDatum: null, stundenProTag: null }, 201);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/langzeitkrankmeldungen');
    await expect(page.getByText(/Der Betrieb hat bis 14\.03\.2026 Lohn gezahlt/)).toBeVisible();

    await page.getByRole('button', { name: 'Auf Krankengeld umstellen' }).click();

    const dialog = page.getByRole('dialog').filter({ has: page.getByRole('heading', { name: 'Auf Krankengeld umstellen' }) });
    await expect(dialog).toBeVisible();
    await expect(dialog.getByText('15.03.2026')).toBeVisible();
    expect(phasenBodies).toEqual([]);

    // Info-Knopf geöffnet mit prüfen: nichts abgeschnitten, nichts überdeckt.
    await dialog.getByRole('button', { name: 'Mehr zu: Krankengeld ab' }).click();
    const info = page.getByRole('dialog', { name: 'Krankengeld ab' });
    await expect(info).toContainText('endet automatisch am Tag vor dem gewählten Beginn');
    await designPruefung(page, testInfo, 'lange-krankheit-krankengeld-dialog', {
        primaerAktion: dialog.getByRole('button', { name: 'Umstellen' }),
    });
    await page.keyboard.press('Escape');
    await expect(info).toHaveCount(0);

    await dialog.getByRole('button', { name: 'Umstellen' }).click();

    await expect(page.getByText('Auf Krankengeld umgestellt.')).toBeVisible();
    expect(phasenBodies).toEqual([{ typ: 'KRANKENGELD', vonDatum: '2026-03-15', bisDatum: null, stundenProTag: null }]);
    await expect(dialog).toHaveCount(0);
});

// Fehler B: Der Knopf schickte immer heute als letzten Krankheitstag und sagte zugleich „ab heute im Einsatz“.
test('„Wieder voll im Einsatz“ fragt den ersten Arbeitstag ab und schickt den Vortag; ein Fehler lässt die Eingabe stehen', async ({ page }, testInfo) => {
    await stubApi(page);
    const enden: (string | null)[] = [];
    await page.route('**/api/langzeitkrankmeldungen/2/beenden**', (route) => {
        enden.push(new URL(route.request().url()).searchParams.get('ende'));
        return enden.length === 1
            ? json(route, { message: 'Der Server hat das Datum abgelehnt.' }, 400)
            : json(route, { ...MELDUNG_LANGER_NAME, status: 'BEENDET' });
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/langzeitkrankmeldungen');
    const karte = page.locator('[data-meldung-id="2"]');
    await karte.getByRole('button', { name: 'Details anzeigen' }).click();
    await karte.getByRole('button', { name: 'Wieder voll im Einsatz' }).click();

    const dialog = page.getByRole('dialog', { name: 'Wieder voll im Einsatz' });
    const abschliessen = dialog.getByRole('button', { name: 'Krankmeldung abschließen' });
    await expect(dialog.getByText('Letzter Krankheitstag: 29.03.2026')).toBeVisible();
    await expect(dialog.getByText(/Die Tage nach dem 14\.03\.2026 sind noch nicht auf Krankengeld umgestellt/)).toBeVisible();
    await designPruefung(page, testInfo, 'lange-krankheit-beenden-dialog', { primaerAktion: abschliessen });

    await dialog.getByRole('button', { name: 'Mehr zu: Erster Arbeitstag' }).click();
    await expect(page.getByRole('dialog', { name: 'Erster Arbeitstag', exact: true })).toContainText('Die Krankmeldung endet am Tag davor.');
    await designPruefung(page, testInfo, 'lange-krankheit-beenden-info');
    await page.keyboard.press('Escape');

    // Anderer Tag: Der Vortag läuft mit, der Hinweis entfällt, wenn alles in die Lohnfortzahlung passt.
    await dialog.getByRole('button', { name: 'Erster Arbeitstag', exact: true }).click();
    await page.getByRole('button', { name: '15.03.2026', exact: true }).click();
    await expect(dialog.getByText('Letzter Krankheitstag: 14.03.2026')).toBeVisible();
    await expect(dialog.getByText(/noch nicht auf Krankengeld umgestellt/)).toHaveCount(0);

    await abschliessen.click();
    await expect(page.getByText('Der Server hat das Datum abgelehnt.')).toBeVisible();
    await expect(dialog.getByText('Letzter Krankheitstag: 14.03.2026')).toBeVisible();

    await abschliessen.click();
    await expect(page.getByText('Krankmeldung abgeschlossen.')).toBeVisible();
    await expect(dialog).toHaveCount(0);
    expect(enden).toEqual(['2026-03-14', '2026-03-14']);
});

test('ohne Admin-Recht fehlt der Menüpunkt und die Adresse führt zu den Projekten', async ({ page }) => {
    await stubApi(page, AUTH_ME_OHNE_ADMIN);
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/langzeitkrankmeldungen');
    await expect(page).toHaveURL(/\/projekte$/);

    await page.getByRole('button', { name: 'Zeiterfassung', exact: true }).click();
    await expect(page.getByRole('link', { name: 'Urlaubsanträge' })).toBeVisible();
    await expect(page.getByRole('link', { name: 'Lange Krankheit' })).toHaveCount(0);
});

const VORSCHLAG = { mitarbeiterId: 10, mitarbeiterName: 'Max Mustermann', beginn: '2026-03-02', tage: 29 };

test('Vorschlag und Link aus der Glocke öffnen das ausgefüllte Formular', async ({ page }, testInfo) => {
    await stubApi(page);
    await page.route('**/api/langzeitkrankmeldungen/vorschlaege', (route) => json(route, [VORSCHLAG]));
    await stubbeZeiterfassungSichtbarkeit(page);
    await page.goto('/langzeitkrankmeldungen?neu=1&mitarbeiterId=10&beginn=2026-03-02');

    const dialog = page.getByRole('dialog', { name: 'Neue lange Krankheit' });
    await expect(dialog.getByText('Mustermann, Max')).toBeVisible();
    await expect(dialog.getByText('02.03.2026')).toBeVisible();
    await expect(dialog.getByText('12.04.2026')).toBeVisible();
    await expect(page).toHaveURL(/\/langzeitkrankmeldungen$/);
    await designPruefung(page, testInfo, 'lange-krankheit-neu-dialog', { primaerAktion: dialog.getByRole('button', { name: 'Speichern' }) });
    await dialog.getByRole('button', { name: 'Abbrechen' }).click();
    await expect(dialog).toHaveCount(0);

    await expect(page.getByText('Max Mustermann ist seit 02.03.2026 krank (29 Tage).')).toBeVisible();
    await expect(page.locator('[data-meldung-id="1"]')).toBeVisible();
    await designPruefung(page, testInfo, 'lange-krankheit-vorschlag');
    await page.getByRole('button', { name: 'Neue lange Krankheit für Max Mustermann' }).click();
    await expect(dialog.getByText('02.03.2026')).toBeVisible();
});

test('Offene Punkte: ein roter Knopf, Urlaub erst nach Rückfrage zurück, Gespräch vermerkt', async ({ page }, testInfo) => {
    let stand = { ...MELDUNG_LANGER_NAME, bemFaellig: true, urlaubInKrankheit: { tage: 5, von: '2026-03-09', bis: '2026-03-13' } as { tage: number; von: string; bis: string } | null };
    const aufrufe: string[] = [];
    await stubApi(page);
    await page.route('**/api/langzeitkrankmeldungen/2', (route) => json(route, { ...stand, stufenplanTage: [] }));
    await page.route('**/api/langzeitkrankmeldungen/2/*?version=*', (route) => {
        const aktion = new URL(route.request().url()).pathname.split('/').pop()!;
        aufrufe.push(aktion);
        stand = aktion === 'urlaub-zurueckgeben'
            ? { ...stand, version: 4, urlaubInKrankheit: null, attestBestaetigtAm: '2026-03-30' }
            : { ...stand, version: 5, bemFaellig: false, bemAngebotenAm: '2026-03-30' };
        return json(route, stand);
    });
    await stubbeZeiterfassungSichtbarkeit(page);
    // Der Link aus der Glocke klappt die Karte auf.
    await page.goto('/langzeitkrankmeldungen?meldungId=2');
    const karte = page.locator('[data-meldung-id="2"]');
    await expect(karte.getByText('Verlauf')).toBeVisible();
    // Auch auf dem Handy ist sofort zu sehen, um wen es geht.
    await expect(karte.getByRole('heading', { name: `${LANGER_NACHNAME}, Erika` })).toBeInViewport();
    await expect(karte.locator('li[aria-current="step"]')).toContainText('Krankenkasse zahlt');
    await expect(karte.locator('button.bg-rose-600')).toHaveText(['Auf Krankengeld umstellen']);
    await expect(karte.getByText('5 Urlaubstage liegen in der Krankheit (09.03.2026 bis 13.03.2026).')).toBeVisible();
    await designPruefung(page, testInfo, 'lange-krankheit-offene-punkte', { primaerAktion: karte.getByRole('button', { name: 'Auf Krankengeld umstellen' }) });

    // Wer jetzt abschließen will, wird an den offenen Urlaub erinnert.
    await karte.getByRole('button', { name: 'Wieder voll im Einsatz' }).click();
    const abschluss = page.getByRole('dialog', { name: 'Wieder voll im Einsatz' });
    await expect(abschluss.getByText(/^5 Urlaubstage liegen noch in der Krankheit/)).toBeVisible();
    await designPruefung(page, testInfo, 'lange-krankheit-beenden-mit-urlaub', { primaerAktion: abschluss.getByRole('button', { name: 'Krankmeldung abschließen' }) });
    await abschluss.getByRole('button', { name: 'Abbrechen' }).click();

    await karte.getByRole('button', { name: 'Attest liegt vor, Urlaub zurückgeben' }).click();
    const frage = page.getByRole('dialog', { name: 'Liegt das Attest vor?' });
    await expect(frage).toBeVisible();
    expect(aufrufe).toEqual([]);
    await designPruefung(page, testInfo, 'lange-krankheit-attest-frage');
    await frage.getByRole('button', { name: 'Urlaub zurückgeben' }).click();
    await expect(karte.getByText(/Attest bestätigt am 30\.03\.2026/)).toBeVisible();

    await karte.getByRole('button', { name: 'Gespräch angeboten' }).click();
    await expect(karte.getByText('Gespräch angeboten am 30.03.2026.')).toBeVisible();
    expect(aufrufe).toEqual(['urlaub-zurueckgeben', 'gespraech-angeboten']);
});
