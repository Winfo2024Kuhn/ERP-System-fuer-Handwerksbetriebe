import { describe, expect, it } from 'vitest';
import type { Zahlungsart } from '../../../types';
import { beleg } from '../belegTestdaten';
import { andereZahlungsarten, zahlungsartFuer, bezahltAmAus, zahlungsstand, zahlstandGrundAus, zahlwegAus, zahlwegOptionen } from './zahlweg';

const arten: Zahlungsart[] = ['Bar', 'EC-Karte', 'Überweisung', 'Lastschrift', 'PayPal', 'Rechnung', 'Privat bezahlt']
    .map((bezeichnung, i) => ({ id: i + 1, bezeichnung, aktiv: true, sortierung: i }));

describe('zahlwegAus', () => {
    it.each([
        ['Bar', 'BELEG', 'BAR'], ['EC-Karte', 'RECHNUNG', 'KARTE'], ['Privat bezahlt', 'BELEG', 'PRIVAT'], ['PayPal', 'BELEG', 'ANDERS'],
        ['Überweisung', 'RECHNUNG', 'OFFEN'], ['Lastschrift', 'RECHNUNG', 'OFFEN'], ['Rechnung', 'RECHNUNG', 'OFFEN'], [null, 'RECHNUNG', 'OFFEN'],
        ['Überweisung', 'BELEG', 'BANK'], ['Rechnung', 'BELEG', null], [null, 'BELEG', null],
    ])('%s bei %s ist %s', (zahlungsart, art, weg) => {
        expect(zahlwegAus(beleg({ zahlungsart }), art as string)).toBe(weg);
    });
    it('eine Rechnung, die schon als bezahlt bekannt ist, ist nicht offen', () => {
        expect(zahlwegAus(beleg({ zahlungsart: 'Überweisung', eingangsrechnungBezahlt: true }), 'RECHNUNG')).toBe('BANK');
        expect(zahlwegAus(beleg({ zahlungsart: 'Lastschrift', eingangsrechnungBezahlt: true }), 'RECHNUNG')).toBe('ANDERS');
    });
    it('wiederholt der Beleg eine bezahlte Rechnung, ist er auch nicht offen', () => {
        const vorhandenesDokument = { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: true, offenWeil: null };
        expect(zahlwegAus(beleg({ zahlungsart: 'Überweisung', eingangsrechnungBezahlt: null, vorhandenesDokument }), 'RECHNUNG')).toBe('BANK');
        expect(zahlwegAus(beleg({ zahlungsart: 'Rechnung', vorhandenesDokument }), 'RECHNUNG')).toBeNull();
        expect(zahlwegAus(beleg({ zahlungsart: 'Überweisung', vorhandenesDokument: { ...vorhandenesDokument, bezahlt: false } }), 'RECHNUNG')).toBe('OFFEN');
    });
    it('die eigene Wahl am Beleg geht der vorhandenen Rechnung vor', () => {
        const vorhandenesDokument = { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: true, bezahltAm: '2026-12-18', offenWeil: null };
        const b = (teil: object) => beleg({ zahlungsart: 'Überweisung', belegDatum: '2026-12-10', vorhandenesDokument, ...teil });
        expect(zahlwegAus(b({ eingangsrechnungBezahlt: false }), 'RECHNUNG')).toBe('OFFEN');
        expect(bezahltAmAus(b({ eingangsrechnungBezahlt: false }))).toBe('2026-12-10');
        expect(bezahltAmAus(b({ eingangsrechnungBezahlt: true, eingangsrechnungBezahltAm: '2026-12-12' }))).toBe('2026-12-12');
        expect(bezahltAmAus(b({ eingangsrechnungBezahlt: true, eingangsrechnungBezahltAm: null }))).toBe('');
        expect(bezahltAmAus(b({ eingangsrechnungBezahlt: null }))).toBe('2026-12-18');
        expect(zahlwegAus(b({ eingangsrechnungBezahlt: true, vorhandenesDokument: { ...vorhandenesDokument, bezahlt: false } }), 'RECHNUNG')).toBe('BANK');
    });
    it('eine Barausgabe ohne Zahlungsart ist bar', () => {
        expect(zahlwegAus(beleg({ zahlungsart: null, belegKategorie: 'KASSE_AUSGABE' }), 'BELEG')).toBe('BAR');
    });
});

describe('Rechnung, die schon bezahlt sein muss', () => {
    const vorauskasse = { bezahlt: true, grund: 'VORAUSKASSE' as const };
    const b = (teil: object) => beleg({ zahlungsart: null, zahlstandVorschlag: vorauskasse, ...teil });
    it.each([
        [null, 'BANK'], ['Rechnung', 'BANK'], ['Überweisung', 'BANK'], ['Lastschrift', 'ANDERS'], ['EC-Karte', 'KARTE'],
    ])('mit Zahlungsart %s steht %s vorn, nie „Noch nicht“', (zahlungsart, weg) => {
        expect(zahlwegAus(b({ zahlungsart }), 'RECHNUNG')).toBe(weg);
    });
    it('nennt den Grund und belegt das Datum wie üblich vor', () => {
        expect(zahlstandGrundAus(b({}))).toBe('VORAUSKASSE');
        expect(zahlstandGrundAus(b({ zahlstandVorschlag: { bezahlt: true, grund: 'LAUT_RECHNUNG' } }))).toBe('LAUT_RECHNUNG');
        expect(bezahltAmAus(b({ belegDatum: '2026-12-10' }))).toBe('2026-12-10');
    });
    it('eine gespeicherte Wahl, die vorhandene Rechnung und ein geprüfter Beleg gehen vor', () => {
        const vorhandenesDokument = { dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-1', bezahlt: false, offenWeil: null };
        for (const teil of [{ eingangsrechnungBezahlt: false }, { vorhandenesDokument }, { status: 'VALIDIERT' }]) {
            expect(zahlwegAus(b(teil), 'RECHNUNG')).toBe('OFFEN');
            expect(zahlstandGrundAus(b(teil))).toBeNull();
        }
        expect(zahlstandGrundAus(b({ zahlstandVorschlag: null }))).toBeNull();
    });
    it('ein Kassenbon ohne erkannte Zahlungsart bleibt eine Frage', () => {
        expect(zahlwegAus(b({}), 'BELEG')).toBeNull();
    });
});

describe('Auswahl', () => {
    it('„Noch nicht“ gibt es nur bei Rechnungen', () => {
        expect(zahlwegOptionen('RECHNUNG', true).map(o => o.text)).toEqual(['Noch nicht', 'Bank', 'EC-Karte', 'Bar', 'Privat', 'Anders']);
        expect(zahlwegOptionen('BELEG', false).map(o => o.text)).toEqual(['Bank', 'EC-Karte', 'Bar', 'Privat']);
    });
    it('unter „Anders“ stehen nur die übrigen Zahlungsarten aus den Stammdaten', () => {
        expect(andereZahlungsarten(arten, '')).toEqual(['Lastschrift', 'PayPal']);
        expect(andereZahlungsarten(arten, 'Scheck')).toEqual(['Lastschrift', 'PayPal', 'Scheck']);
    });
});

describe('was der Server bekommt', () => {
    it.each([
        ['BAR', '', null, 'Bar'], ['KARTE', '', null, 'EC-Karte'], ['BANK', '', null, 'Überweisung'], ['PRIVAT', '', null, 'Privat bezahlt'],
        ['ANDERS', 'PayPal', null, 'PayPal'], ['OFFEN', '', 'Lastschrift', 'Lastschrift'], ['OFFEN', '', 'Bar', 'Rechnung'], ['OFFEN', '', null, 'Rechnung'],
    ] as const)('%s mit „%s“ (vorher %s) wird %s', (weg, andere, vorher, soll) => {
        expect(zahlungsartFuer('RECHNUNG', weg, andere, vorher)).toBe(soll);
    });
    it('ein Lieferschein verliert Bargeld, behält aber alles andere', () => {
        expect(zahlungsartFuer('LIEFERSCHEIN', 'BAR', '', 'Bar')).toBe('Rechnung');
        expect(zahlungsartFuer('LIEFERSCHEIN', null, '', null)).toBeNull();
        expect(zahlungsartFuer('LIEFERSCHEIN', null, '', 'Überweisung')).toBe('Überweisung');
    });
    it('Zahlungsstand: offen, bezahlt am, oder gar nichts bei einem Lieferschein', () => {
        expect(zahlungsstand('RECHNUNG', 'OFFEN', '2026-12-01')).toEqual({ zahlungsstatus: 'OFFEN', bezahltAm: null });
        expect(zahlungsstand('RECHNUNG', 'BANK', '2026-12-01')).toEqual({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-12-01' });
        expect(zahlungsstand('LIEFERSCHEIN', null, '2026-12-01')).toEqual({});
    });
});
