import { designPruefung } from './hilfen/design';
import { beleg, stubbeKasse } from './hilfen/kasse';
import { expect, test } from './hilfen/test';
import { tippflaechenGrossGenug } from './hilfen/tippflaechen';

/** Gescannte Rechnungen, die es beim Lieferanten schon gibt: Die Meldung sagt, wie sie dort steht. Nur Dummy-Daten. */

const dokument = { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: true, bezahltAm: '2026-12-18', offenWeil: null };
const rechnung = { dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'EC-Karte', lieferantId: 8, lieferantName: 'Stahlhandel Beispiel GmbH', gegenpartei: null, platz: 'RECHNUNGEN', seite: 'BELEGE' };

test('Schon vorhanden: einmal bezahlt, einmal offen wegen des Betrags, mit Sprung zu Offene Posten', async ({ page }, info) => {
    await stubbeKasse(page, { belege: [
        beleg({ ...rechnung, id: 1, belegNummer: 'RE-1', nachSpeichern: { uebernahme: 'SCHON_VORHANDEN', vorhandenesDokument: dokument } }),
        beleg({ ...rechnung, id: 2, belegNummer: 'RE-2', nachSpeichern: { uebernahme: 'SCHON_VORHANDEN', vorhandenesDokument: { ...dokument, dokumentNummer: 'RE-2', bezahlt: false, offenWeil: 'BETRAG_WEICHT_AB' } } }),
    ] });
    await page.goto('/belege');
    await page.getByRole('button', { name: 'Der Reihe nach prüfen' }).click();
    const fenster = page.getByRole('dialog', { name: 'Belege prüfen', exact: true });
    await fenster.getByRole('button', { name: 'Speichern & nächster Beleg' }).click();
    await expect(fenster.getByText('Beleg gespeichert. Rechnung RE-1 war schon da und ist als bezahlt eingetragen.')).toBeVisible();
    await designPruefung(page, info, 'schon-da-bezahlt');
    await fenster.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText('Beleg gespeichert. Rechnung RE-2 war schon da und bleibt offen, weil der Betrag abweicht. Ist sie bezahlt, trag das in Offene Posten ein.')).toBeVisible();
    await designPruefung(page, info, 'schon-da-offen');
    await page.getByRole('button', { name: 'Zu Offene Posten' }).click();
    await expect(page).toHaveURL(/\/offeneposten/);
    // „Bezahlte anzeigen“ gehört zum richtigen Reiter: Hier stehen Lieferantenrechnungen.
    await expect(page.getByText('Keine offenen Eingangsrechnungen')).toBeVisible();
});

test('Bezahlte Rechnung wieder geöffnet: Notiz lässt den Zahlstand in Ruhe, „Noch nicht“ sagt, wo es geht', async ({ page }, info) => {
    const s = await stubbeKasse(page, { belege: [beleg({ ...rechnung, id: 1, status: 'VALIDIERT', zahlungsart: 'Überweisung', belegNummer: 'RE-1', eingangsrechnungBezahlt: null, vorhandenesDokument: dokument, nachSpeichern: { uebernahme: 'SCHON_VORHANDEN' } })] });
    await page.goto('/belege?belegId=1&bearbeiten=1');
    const fenster = page.getByRole('dialog', { name: 'Beleg bearbeiten' });
    await expect(fenster.getByText('Vom Bankkonto bezahlt am 18.12.2026')).toBeVisible();
    await fenster.getByRole('button', { name: 'Angaben bearbeiten' }).click();
    await fenster.getByLabel('Notiz').fill('Garantie bis 2028');
    await fenster.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText(/war schon da und ist als bezahlt eingetragen/)).toBeVisible();
    expect(s.gespeichert[0].body).not.toHaveProperty('zahlungsstatus');

    await page.goto('/belege?belegId=1&bearbeiten=1');
    await fenster.getByRole('button', { name: 'Zahlweg wechseln' }).click();
    await fenster.getByRole('radio', { name: 'Noch nicht' }).click();
    await expect(fenster.getByTestId('folge')).toContainText('Rechnung RE-1 ist schon als bezahlt eingetragen und bleibt es.');
    await designPruefung(page, info, 'schon-da-noch-nicht', { primaerAktion: fenster.getByRole('button', { name: 'Speichern', exact: true }) });
    await page.setViewportSize({ width: 390, height: 844 });
    await designPruefung(page, info, 'schon-da-noch-nicht-handy');
    await tippflaechenGrossGenug(fenster);
    await fenster.getByRole('button', { name: 'Speichern', exact: true }).click();
    await expect(page.getByText(/bleibt als bezahlt eingetragen\. Stimmt das nicht, nimm in Offene Posten/)).toBeVisible();
    expect(s.gespeichert[1].body).toMatchObject({ zahlungsstatus: 'OFFEN' });

    // Die Korrektur bleibt stehen, auch wenn die vorhandene Rechnung weiter bezahlt ist.
    await page.goto('/belege?belegId=1&bearbeiten=1');
    await expect(fenster.getByRole('radio', { name: 'Noch nicht' })).toBeChecked();
    await expect(fenster.getByTestId('folge')).toContainText('Rechnung RE-1 ist schon als bezahlt eingetragen und bleibt es.');
});
