import { describe, expect, it } from 'vitest';
import type { VorhandenesDokument } from '../../../types';
import { beleg } from '../belegTestdaten';
import { papierUnveraendert, pruefFormular } from './pruefFormular';
import { schonBezahltSatz, vorhandenMeldung } from './vorhandenesDokument';

const dokument = (teil: Partial<VorhandenesDokument> = {}): VorhandenesDokument => ({ dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: true, offenWeil: null, ...teil });
const doppelt = (teil: Partial<VorhandenesDokument> = {}) => beleg({ dokumentTyp: 'RECHNUNG', belegNummer: 'RE-1', lieferantId: 8, zahlungsart: 'Rechnung', platz: 'RECHNUNGEN', vorhandenesDokument: dokument(teil) });
const WEG = 'Stimmt das nicht, nimm in Offene Posten unter „Eingangsrechnungen“ den Haken „Bezahlt“ heraus. Dafür dort „Bezahlte anzeigen“ anhaken.';

describe('Meldung, wenn es das Papier schon gab', () => {
    it.each([
        ['bezahlt', {}, true, 'success', 'Rechnung RE-1 war schon da und ist als bezahlt eingetragen.', '/rechnungsuebersicht'],
        ['bezahlt, aber „Noch nicht“ gewählt', {}, false, 'warning', `Rechnung RE-1 war schon da und bleibt als bezahlt eingetragen. ${WEG}`, '/offeneposten?tab=eingang'],
        ['bezahlt, nichts gewählt', {}, null, 'success', 'Rechnung RE-1 war schon da und ist als bezahlt eingetragen.', '/rechnungsuebersicht'],
        ['offen, nichts gewählt', { bezahlt: false }, null, 'success', 'Rechnung RE-1 war schon da und ist noch offen.', '/offeneposten?tab=eingang'],
        ['anderer Betrag', { bezahlt: false, offenWeil: 'BETRAG_WEICHT_AB' }, true, 'warning', 'Rechnung RE-1 war schon da und bleibt offen, weil der Betrag abweicht. Ist sie bezahlt, trag das in Offene Posten ein.', '/offeneposten?tab=eingang'],
        ['teils privat', { bezahlt: false, offenWeil: 'TEILS_PRIVAT' }, true, 'warning', 'Rechnung RE-1 war schon da und bleibt offen, weil ein Teil des Belegs privat ist. Ist sie bezahlt, trag das in Offene Posten ein.', '/offeneposten?tab=eingang'],
        ['wieder geöffnet', { bezahlt: false, offenWeil: 'WIEDER_GEOEFFNET' }, true, 'warning', 'Rechnung RE-1 war schon da und bleibt offen, weil sie wieder auf offen gesetzt wurde. Ist sie bezahlt, trag das in Offene Posten ein.', '/offeneposten?tab=eingang'],
        ['offen, Grund unbekannt', { bezahlt: false }, true, 'warning', 'Rechnung RE-1 war schon da und ist noch offen. Ist sie bezahlt, trag das in Offene Posten ein.', '/offeneposten?tab=eingang'],
        ['offen und so gewählt', { bezahlt: false }, false, 'success', 'Rechnung RE-1 war schon da und ist noch offen.', '/offeneposten?tab=eingang'],
        ['unbekannter Grund', { bezahlt: false, offenWeil: 'NEU' as never }, true, 'warning', 'Rechnung RE-1 war schon da und ist noch offen. Ist sie bezahlt, trag das in Offene Posten ein.', '/offeneposten?tab=eingang'],
        ['ohne Nummer', { dokumentNummer: null }, true, 'success', 'Rechnung war schon da und ist als bezahlt eingetragen.', '/rechnungsuebersicht'],
    ] as const)('%s', (_, teil, gewaehltBezahlt, art, text, pfad) => {
        expect(vorhandenMeldung(doppelt(teil), gewaehltBezahlt)).toMatchObject({ art, text: `Beleg gespeichert. ${text}`, ziel: { pfad } });
    });

    it.each([['LIEFERSCHEIN', 'Lieferschein'], ['ANGEBOT', 'Angebot'], ['AUFTRAGSBESTAETIGUNG', 'Auftragsbestätigung'], ['WERKSTOFFZEUGNIS', 'Werkstoffzeugnis']])('%s: kein Wort über Bezahlen', (dokumentTyp, wort) => {
        const meldung = vorhandenMeldung({ ...doppelt({ dokumentTyp, dokumentNummer: '12', bezahlt: null }), platz: 'BESTELLUNGEN' }, true);
        expect(meldung).toEqual({ art: 'success', text: `Beleg gespeichert. ${wort} 12 war schon da, nichts wurde doppelt angelegt.` });
    });

    it.each([['fehlt', null], ['SONSTIG', dokument({ dokumentTyp: 'SONSTIG', bezahlt: null })], ['BELEG', dokument({ dokumentTyp: 'BELEG', bezahlt: null })], ['unbekannte Art', dokument({ dokumentTyp: 'NEUE_ART', bezahlt: null })]])('behauptet nichts: %s', (_, vorhandenesDokument) => {
        expect(vorhandenMeldung({ ...doppelt(), vorhandenesDokument }, true)).toEqual({ art: 'success', text: 'Beleg gespeichert. Das Papier war beim Lieferanten schon da, nichts wurde doppelt angelegt.' });
    });
});

describe('vor dem Speichern', () => {
    const f = (teil = {}) => ({ ...pruefFormular(doppelt()), ...teil });

    it('sagt bei „Noch nicht“, dass die Rechnung bezahlt bleibt und wo das zu ändern ist', () => {
        expect(schonBezahltSatz(doppelt(), f({ weg: 'OFFEN' }))).toBe(`Rechnung RE-1 ist schon als bezahlt eingetragen und bleibt es. ${WEG}`);
    });
    it('sagt ohne Auswahl nur, dass sie schon bezahlt ist', () => {
        expect(schonBezahltSatz(doppelt(), f({ weg: null }))).toBe('Rechnung RE-1 ist schon als bezahlt eingetragen und bleibt es.');
    });
    it('schweigt, wenn „bezahlt“ gewählt ist, die Rechnung offen ist oder es eine andere wird', () => {
        expect(schonBezahltSatz(doppelt(), f({ weg: 'BANK' }))).toBeNull();
        expect(schonBezahltSatz(doppelt({ bezahlt: false }), f({ weg: 'OFFEN' }))).toBeNull();
        for (const anders of [{ lieferantId: 9 }, { belegNummer: 'RE-2' }, { betragBrutto: '21' }, { belegDatum: '2026-09-10' }, { art: 'GUTSCHRIFT' }]) {
            expect(papierUnveraendert(doppelt(), f(anders))).toBe(false);
            expect(schonBezahltSatz(doppelt(), f({ weg: 'OFFEN', ...anders }))).toBeNull();
        }
    });
});
