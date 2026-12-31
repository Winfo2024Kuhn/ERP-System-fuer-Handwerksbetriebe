import { describe, expect, it } from 'vitest';
import type { BelegPlatz } from '../../../types';
import { beleg } from '../belegTestdaten';
import { belegAdresse, speicherMeldung } from './speicherMeldung';

const gespeichert = { geprueft: true, verlaesstKasse: false, bezahlt: true };

describe('Meldung nach dem Speichern', () => {
    it.each([
        ['KASSE', 'Beleg gespeichert. Steht jetzt in Kasse.', '/kasse?monat=2026-09&belegId=1'],
        ['KASSE_UND_RECHNUNGEN', 'Beleg gespeichert. Steht jetzt in Kasse und Rechnungen.', '/kasse?monat=2026-09&belegId=1'],
        ['RECHNUNGEN', 'Beleg gespeichert. Steht jetzt in Rechnungen.', '/rechnungsuebersicht'],
        ['RECHNUNGEN_UND_OFFENE_POSTEN', 'Beleg gespeichert. Steht jetzt in Rechnungen und Offene Posten.', '/offeneposten?tab=eingang'],
        ['KASSENBONS', 'Beleg gespeichert. Steht jetzt in Belege, Kassenbons.', '/belege?reiter=kassenbons&belegId=1'],
        ['BESTELLUNGEN', 'Beleg gespeichert. Steht jetzt in Bestellungen.', '/bestellungen'],
    ] as [BelegPlatz, string, string][])('%s sagt, wo der Beleg steht, und führt dorthin', (platz, text, pfad) => {
        const meldung = speicherMeldung(beleg({ platz, status: 'VALIDIERT' }), gespeichert);
        expect(meldung).toMatchObject({ art: 'success', text, ziel: { pfad } });
    });

    it('sagt beim Wechsel aus der Kasse, wo der Beleg wartet', () => {
        const meldung = speicherMeldung(beleg({ platz: 'KASSENBONS' }), { ...gespeichert, verlaesstKasse: true });
        expect(meldung.text).toBe('Kommt nicht in die Kasse. Wartet jetzt unter Belege, Noch zu prüfen.');
        expect(meldung.ziel).toEqual({ label: 'Beleg öffnen', pfad: '/belege?belegId=1' });
    });

    it('verspricht beim Zwischenspeichern keinen neuen Platz', () => {
        expect(speicherMeldung(beleg({ platz: 'KASSE' }), { ...gespeichert, geprueft: false }))
            .toEqual({ art: 'success', text: 'Beleg zwischengespeichert. Er wartet weiter auf die Prüfung.', ziel: null });
    });

    it('nennt bei einem Doppel Papier und tatsächlichen Stand', () => {
        const vorhandenesDokument = { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: false, offenWeil: 'BETRAG_WEICHT_AB' as const };
        expect(speicherMeldung(beleg({ platz: 'RECHNUNGEN', uebernahme: 'SCHON_VORHANDEN', vorhandenesDokument }), gespeichert)).toMatchObject({ art: 'warning',
            text: 'Beleg gespeichert. Rechnung RE-1 war schon da und bleibt offen, weil der Betrag abweicht. Ist sie bezahlt, trag das in Offene Posten ein.', ziel: { pfad: '/offeneposten?tab=eingang' } });
    });

    it('führt ein Doppel ohne eigenes Ziel dorthin, wo es steht', () => {
        expect(speicherMeldung(beleg({ platz: 'BESTELLUNGEN', uebernahme: 'SCHON_VORHANDEN' }), gespeichert).ziel).toEqual({ label: 'Zu den Bestellungen', pfad: '/bestellungen' });
    });

    it('nennt bei fest gebuchten Belegen nur, was sich geändert hat', () => {
        expect(speicherMeldung(beleg({ festgeschrieben: true, status: 'VALIDIERT', platz: 'KASSE' }), gespeichert))
            .toEqual({ art: 'success', text: 'Konto und Notiz gespeichert.', ziel: null });
    });

    it('warnt, wenn an der Rechnung bewusst nichts geändert wurde', () => {
        expect(speicherMeldung(beleg({ uebernahme: 'UNVERAENDERT' }), gespeichert)).toMatchObject({ art: 'warning',
            text: 'Beleg gespeichert. Die Rechnung ist schon genehmigt oder bezahlt. Betrag, Datum und Nummer bleiben dort, wie sie sind.' });
    });
});

describe('Adresse eines Belegs', () => {
    it('führt Bargeld in den passenden Monat der Kasse, alles andere zu den Belegen', () => {
        expect(belegAdresse({ id: 5, seite: 'KASSE', belegDatum: '2026-11-30' })).toBe('/kasse?monat=2026-11&belegId=5');
        expect(belegAdresse({ id: 5, seite: 'KASSE', belegDatum: null })).toBe('/kasse?belegId=5');
        expect(belegAdresse({ id: 6, seite: 'BELEGE', belegDatum: '2026-11-30' })).toBe('/belege?belegId=6');
    });
});
