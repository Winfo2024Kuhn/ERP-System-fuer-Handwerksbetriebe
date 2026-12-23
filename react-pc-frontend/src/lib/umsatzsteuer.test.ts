import { describe, expect, it } from 'vitest';
import { anteilAlsSatz, istSteuerfrei, kurzVermerk, mitSteuer, nettoAusBrutto, nettoZusatz, steuerAusDokument, steuerBetrag } from './umsatzsteuer';

describe('steuerBetrag', () => {
    it('rechnet in Cent wie das PDF (HALF_UP): 42,50 € mit 19 % sind 8,08 €', () => {
        expect(steuerBetrag(42.5, 0.19)).toBe(8.08);
        expect(steuerBetrag(-42.5, 0.19)).toBe(-8.08);
        expect(steuerBetrag(3200, 0.19)).toBe(608);
    });

    it('ist ohne Umsatzsteuer genau 0, auch bei Minusbeträgen kein „-0“', () => {
        expect(steuerBetrag(3200, 0)).toBe(0);
        expect(Object.is(steuerBetrag(-5, 0), 0)).toBe(true);
    });

    it('nimmt jeden Satz, ohne Rundungsfehler im Prozentsatz', () => {
        expect(steuerBetrag(100, 0.07)).toBe(7);
        expect(steuerBetrag(0.5, 0.07)).toBe(0.04);
    });

    it('rechnet alte Belege mit 16 % und krumme Sätze', () => {
        expect(steuerBetrag(1000, 0.16)).toBe(160);
        expect(steuerBetrag(1000, 0.1353)).toBe(135.3);
        expect(anteilAlsSatz(0.16)).toBe(0.16);
    });
});

describe('nettoZusatz', () => {
    it('steht nur, wenn es Umsatzsteuer gibt', () => {
        expect(nettoZusatz(0.19)).toBe(' (netto)');
        expect(nettoZusatz(undefined)).toBe(' (netto)');
        expect(nettoZusatz(0)).toBe('');
    });
});

describe('mitSteuer und nettoAusBrutto', () => {
    it('3.200 € bleiben als Kleinunternehmer 3.200 €', () => {
        expect(mitSteuer(3200, 0)).toBe(3200);
        expect(nettoAusBrutto(3200, 0)).toBe(3200);
    });

    it('rechnen mit 19 % wie bisher', () => {
        expect(mitSteuer(3200, 0.19)).toBe(3808);
        expect(nettoAusBrutto(1190, 0.19)).toBeCloseTo(1000, 6);
    });
});

describe('Bauleistung an Baubetrieb (§ 13b)', () => {
    it('rechnet wie beim Kleinunternehmer mit einem Betrag, hat aber einen eigenen Vermerk', () => {
        expect(istSteuerfrei({ steuerart: 'BAULEISTUNG_13B' })).toBe(true);
        expect(kurzVermerk('BAULEISTUNG_13B')).toBe('ohne Umsatzsteuer (§ 13b UStG)');
        expect(kurzVermerk('KLEINUNTERNEHMER')).toBe('ohne Umsatzsteuer (§ 19 UStG)');
    });
});

describe('steuerAusDokument', () => {
    it('liest Art, Satz und Hinweis aus dem Dokument', () => {
        expect(steuerAusDokument({ steuerart: 'KLEINUNTERNEHMER', mwstSatz: 0, steuerHinweis: 'Steuerfrei als Kleinunternehmer nach § 19 UStG.' }))
            .toEqual({ steuerart: 'KLEINUNTERNEHMER', satz: 0, hinweis: 'Steuerfrei als Kleinunternehmer nach § 19 UStG.' });
        expect(steuerAusDokument({ steuerart: 'REGEL', mwstSatz: 0.19, steuerHinweis: null }))
            .toEqual({ steuerart: 'REGEL', satz: 0.19, hinweis: null });
    });

    it('nimmt nie still 19 % an, wenn etwas fehlt', () => {
        expect(steuerAusDokument(null)).toBeNull();
        expect(steuerAusDokument({ mwstSatz: 0.19 })).toBeNull();
        expect(steuerAusDokument({ steuerart: 'REGEL' })).toBeNull();
    });
});

describe('Anzeige', () => {
    it('kennt den kurzen Vermerk je Steuerart', () => {
        expect(kurzVermerk('KLEINUNTERNEHMER')).toBe('ohne Umsatzsteuer (§ 19 UStG)');
        expect(kurzVermerk('REGEL')).toBeNull();
        expect(istSteuerfrei({ steuerart: 'KLEINUNTERNEHMER', satz: 0, hinweis: null })).toBe(true);
        expect(istSteuerfrei({ steuerart: 'REGEL', satz: 0.19, hinweis: null })).toBe(false);
    });

    it('liest den Satz als Anteil und als Prozent', () => {
        expect(anteilAlsSatz(0.19)).toBe(0.19);
        expect(anteilAlsSatz(19)).toBe(0.19);
        expect(anteilAlsSatz(0)).toBe(0);
    });
});
