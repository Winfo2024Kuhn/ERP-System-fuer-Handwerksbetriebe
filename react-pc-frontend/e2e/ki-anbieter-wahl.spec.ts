import type { Route } from '@playwright/test';
import { test, expect } from './hilfen/test';
import { designPruefung } from './hilfen/design';
import { geminiAnbieter, mistralAnbieter, stubbeKiEinstellungen } from './hilfen/ki';

/**
 * KI-Anbieter wählen: Der Admin stellt von Google Gemini auf Mistral um,
 * trägt den Mistral-Schlüssel ein und sieht in „Welche Funktion nutzt was?“
 * jederzeit, was über welchen Anbieter läuft – inklusive Ersatz.
 *
 * Kein Backend: alle /api-Routen sind gestubbt. Nur Test-Schlüssel und Dummy-Daten (DSGVO).
 */

function json(route: Route, body: unknown, status = 200) {
    return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
}

test('Mistral wählen, Schlüssel eintragen, Modell je Funktion festlegen – die Liste zeigt Läuft und Ersatz', async ({ page }, info) => {
    // Auffangnetz zuerst: Playwright fragt die zuletzt registrierte Route zuerst.
    await page.route('**/api/**', route => json(route, {}));
    await page.route('**/api/auth/me', route => json(route, {
        id: 1, displayName: 'Erika Mustermann', username: 'erika', active: true,
        roles: ['ADMIN'], admin: true, requiresInitialSetup: false, kiAktiv: true,
    }));
    await page.route('**/api/notifications/summary**', route => json(route, { totalCount: 0, categories: [], recentItems: [] }));
    await page.route('**/api/telefon/berechtigung', route => json(route, { darfTelefonSehen: false }));
    await page.route('**/api/settings/anfrage-funnel-spamfilter', route => json(route, { aktiv: true }));
    const ki = await stubbeKiEinstellungen(page, { anbieterListe: [mistralAnbieter(), geminiAnbieter(true)] });

    await page.goto('/einstellungen#ki');
    const gruppe = page.getByRole('radiogroup', { name: 'KI-Anbieter wählen' });
    const mistral = gruppe.getByRole('radio', { name: 'Mistral' });
    await expect(gruppe.getByRole('radio', { name: 'Google Gemini' })).toHaveAttribute('aria-checked', 'true');
    const oeffne = (thema: 'Anbieter' | 'Funktionen') => page.getByRole('navigation', { name: /KI/ }).getByRole('link', { name: new RegExp(`^${thema}`) }).click();
    const liste = page.getByRole('list', { name: 'KI-Funktionen' });
    const sprache = liste.getByRole('listitem', { name: 'Spracheingabe in der Handy-App' });
    const dokumente = liste.getByRole('listitem', { name: 'Rechnungen, Lieferscheine und Belege auslesen' });
    await oeffne('Funktionen');
    await expect(sprache).toContainText('Läuft');
    await oeffne('Anbieter');

    // 1. Mistral wählen – noch ohne Schlüssel: deutlicher Hinweis, alles läuft über den Ersatz.
    await mistral.click();
    await expect(mistral).toHaveAttribute('aria-checked', 'true');
    await expect(page.getByRole('note')).toContainText('Für Mistral ist noch kein Schlüssel hinterlegt.');
    await oeffne('Funktionen');
    await expect(dokumente).toContainText('Ersatz');
    await expect(dokumente).toContainText('Google Gemini');
    await oeffne('Anbieter');
    expect(ki.aenderungen[0]).toEqual({ methode: 'PUT', pfad: '/api/settings/ki', body: { anbieter: 'MISTRAL', ersatzErlaubt: true } });

    // 2. Schlüssel für Mistral eintragen: Dokumente laufen über Mistral, Sprache bleibt beim Ersatz.
    const karte = page.getByTestId('ki-anbieter-MISTRAL');
    await karte.getByLabel('Schlüssel für Mistral', { exact: true }).fill('test-schluessel-123');
    await karte.getByRole('button', { name: 'Schlüssel speichern' }).click();
    await expect(karte).toContainText('Schlüssel hinterlegt');
    await expect(page.getByRole('note')).toHaveCount(0);
    // Grün, obwohl die beiden E-Mail-Funktionen aus sind: Sie sind nur nicht eingeschaltet.
    const gruen = page.getByRole('region', { name: 'KI-Funktionen sind an' });
    await expect(gruen).toContainText('1 über Mistral, 2 über Google Gemini. 2 sind nicht eingeschaltet.');
    await designPruefung(page, info, 'ki-kasten-gruen');

    // Ohne Ersatz fehlen Funktionen, die laufen sollten: Der Kasten wird gelb. Mit Ersatz wieder grün.
    const ersatz = page.getByRole('switch', { name: 'Ersatz-Anbieter erlauben' });
    await ersatz.click();
    await expect(page.getByRole('region', { name: 'KI-Funktionen sind teilweise an' }))
        .toContainText('2 eingeschaltete KI-Funktionen laufen gerade nicht.');
    await designPruefung(page, info, 'ki-kasten-gelb');
    await expect(ersatz).toBeEnabled();
    await ersatz.click();
    await expect(gruen).toBeVisible();
    await oeffne('Funktionen');
    await expect(dokumente).toContainText('Läuft');
    await expect(dokumente).toContainText('mistral-medium-latest');
    await expect(sprache).toContainText('Ersatz');
    await expect(sprache).toContainText('Mistral kann das in diesem Programm noch nicht. Es springt Google Gemini ein.');

    // 3. Für Rechnungen ein eigenes, gründlicheres Modell festlegen: Ändern → Mistral → Modell suchen.
    await dokumente.getByRole('button', { name: 'Bearbeiten: Rechnungen, Lieferscheine und Belege auslesen' }).click();
    const segmente = dokumente.getByRole('radiogroup', { name: /Anbieter für/ });
    await expect(segmente.getByRole('radio', { name: /Standard \(Mistral\)/ })).toHaveAttribute('aria-checked', 'true');
    await segmente.getByRole('radio', { name: /^Mistral/ }).click();
    const modellWahl = dokumente.getByLabel('Modell von Mistral');
    const modellListe = page.waitForResponse(res => new URL(res.url()).pathname === '/api/settings/ki/modelle');
    await modellWahl.click();
    await modellListe;
    await dokumente.getByRole('combobox').fill('large');
    await expect(dokumente.getByRole('option')).toHaveCount(1);
    await designPruefung(page, info, 'ki-anbieter-funktion-modellsuche');
    await dokumente.getByRole('option', { name: /Mistral Large/ }).click();
    await expect(modellWahl).toContainText('Mistral Large (mistral-large-latest)');
    await dokumente.getByRole('button', { name: 'Speichern' }).click();
    await expect(dokumente).toContainText('Eigene Wahl: Mistral · mistral-large-latest');
    await expect(dokumente).toContainText('Läuft');
    expect(ki.aenderungen.at(-1)).toEqual({
        methode: 'PUT', pfad: '/api/settings/ki/funktionen/DOKUMENT_ANALYSE', body: { anbieter: 'MISTRAL', modell: 'mistral-large-latest' },
    });

    // 4. Info zur Funktionsliste: nichts abgeschnitten.
    await page.getByRole('button', { name: 'Mehr zu: Welche Funktion nutzt was?' }).click();
    await expect(page.getByRole('dialog', { name: 'Welche Funktion nutzt was?' })).toContainText('„Ersatz“: Dein Anbieter kann das noch nicht');
    await designPruefung(page, info, 'ki-anbieter-info-funktionsliste');
    await page.keyboard.press('Escape');

    // 5. Antwort-Vorschläge bleiben aus, bis der Admin zustimmt.
    const antworten = liste.getByRole('listitem', { name: 'E-Mail-Antworten vorschlagen' });
    const schalter = antworten.getByRole('switch', { name: 'Einschalten' });
    await expect(schalter).toHaveAttribute('aria-checked', 'false');
    await schalter.click();
    const rueckfrage = page.getByRole('dialog', { name: 'E-Mail-Antworten von der KI vorschlagen lassen?' });
    await expect(rueckfrage).toContainText('der Betreff und deine Stichworte an Mistral');
    await designPruefung(page, info, 'ki-antwort-zustimmung');
    await rueckfrage.getByRole('button', { name: 'Einschalten' }).click();
    await expect(schalter).toHaveAttribute('aria-checked', 'true');
    await expect(antworten).toContainText('Läuft');
    await expect(gruen).toContainText('Eine ist nicht eingeschaltet.');
    expect(ki.aenderungen.at(-1)).toEqual({
        methode: 'PUT', pfad: '/api/settings/ki/funktionen/EMAIL_ANTWORT/zustimmung', body: { zugestimmt: true },
    });

    // 6. Erweitert: Standard-Modelle aufklappen – ganze Seite prüfen.
    await oeffne('Anbieter');
    await karte.getByRole('button', { name: 'Erweitert: Standard-Modelle' }).click();
    await expect(karte.getByLabel('Gründlich', { exact: true })).toContainText('Standard (mistral-large-latest)');
    await designPruefung(page, info, 'ki-anbieter-mistral-gewaehlt', { ganzeSeite: true });

    // 7. Zurück zu Gemini: Die Zustimmung galt Mistral. Der Kasten bleibt grün, die Meldung sagt, was neu einzuschalten ist.
    await gruppe.getByRole('radio', { name: 'Google Gemini' }).click();
    await expect(page.getByRole('alert')).toContainText(
        'Google Gemini ist jetzt der KI-Anbieter. Eine Funktion ist dadurch aus. Schalte sie unter „Funktionen“ für Google Gemini neu ein.');
    await expect(gruen).toContainText('1 über Mistral. 2 sind nicht eingeschaltet.');
    await designPruefung(page, info, 'ki-anbieter-wechsel-meldung');
    await oeffne('Funktionen');
    await expect(schalter).toHaveAttribute('aria-checked', 'false');
});
