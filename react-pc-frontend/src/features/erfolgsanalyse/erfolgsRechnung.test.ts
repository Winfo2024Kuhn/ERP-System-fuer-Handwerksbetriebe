import { describe, expect, it } from 'vitest';
import { berechneErfolg, gewinnJeMonat } from './erfolgsRechnung';
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

function monatMit(monat: number, werte: Partial<MonatsumsatzDto> = {}): MonatsumsatzDto {
    return {
        monat,
        letztesJahr: 0,
        diesesJahr: 0,
        lieferantenkosten: 0,
        lieferantenkostenVorjahr: 0,
        lohnkosten: 0,
        lohnkostenVorjahr: 0,
        ...werte,
    };
}

describe('berechneErfolg', () => {
    it('rechnet Gewinn = Netto − Eingangsrechnungen − gezahlte Löhne', () => {
        const maerz = monatMit(3, { diesesJahr: 23_800, lieferantenkosten: 6_000, lohnkosten: 4_000 });

        const erfolg = berechneErfolg([maerz], null);

        expect(erfolg.brutto).toBeCloseTo(23_800);
        expect(erfolg.netto).toBeCloseTo(20_000);
        expect(erfolg.mwst).toBeCloseTo(3_800);
        expect(erfolg.einkauf).toBeCloseTo(6_000);
        expect(erfolg.loehne).toBeCloseTo(4_000);
        expect(erfolg.ausgaben).toBeCloseTo(10_000);
        expect(erfolg.gewinn).toBeCloseTo(10_000);
    });

    it('summiert übers ganze Jahr, wenn kein Monat gewählt ist', () => {
        const erfolg = berechneErfolg([
            monatMit(1, { diesesJahr: 11_900, lieferantenkosten: 1_000, lohnkosten: 2_000 }),
            monatMit(2, { diesesJahr: 11_900, lieferantenkosten: 500, lohnkosten: 2_500 }),
        ], null);

        expect(erfolg.netto).toBeCloseTo(20_000);
        expect(erfolg.einkauf).toBeCloseTo(1_500);
        expect(erfolg.loehne).toBeCloseTo(4_500);
        expect(erfolg.gewinn).toBeCloseTo(14_000);
    });

    it('nimmt bei gewähltem Monat nur diesen Monat', () => {
        const erfolg = berechneErfolg([
            monatMit(1, { diesesJahr: 11_900, lieferantenkosten: 1_000, lohnkosten: 2_000 }),
            monatMit(2, { diesesJahr: 2_380, lieferantenkosten: 500, lohnkosten: 300 }),
        ], 2);

        expect(erfolg.brutto).toBeCloseTo(2_380);
        expect(erfolg.gewinn).toBeCloseTo(1_200);
    });

    it('zeigt ohne Lohnzahlen (kein Lohnrecht) weder Löhne noch Ausgaben noch Gewinn', () => {
        const erfolg = berechneErfolg([
            monatMit(1, { diesesJahr: 11_900, lieferantenkosten: 1_000, lohnkosten: 2_000 }),
            monatMit(2, { diesesJahr: 11_900, lieferantenkosten: 1_000, lohnkosten: null }),
        ], null);

        expect(erfolg.einkauf).toBeCloseTo(2_000);
        expect(erfolg.loehne).toBeNull();
        expect(erfolg.ausgaben).toBeNull();
        expect(erfolg.gewinn).toBeNull();
    });

    it('liefert ohne Monate lauter Nullen', () => {
        const erfolg = berechneErfolg([], null);
        expect(erfolg).toEqual({
            brutto: 0, netto: 0, mwst: 0, einkauf: 0, loehne: 0, ausgaben: 0, gewinn: 0,
        });
    });
});

describe('gewinnJeMonat', () => {
    it('rechnet je Monat Netto − Eingangsrechnungen − Löhne, ohne Lohnzahl null', () => {
        expect(gewinnJeMonat([
            monatMit(3, { diesesJahr: 23_800, lieferantenkosten: 6_000, lohnkosten: 4_000 }),
            monatMit(4, { diesesJahr: 11_900, lieferantenkosten: 1_000, lohnkosten: null }),
        ])).toEqual([expect.closeTo(10_000), null]);
    });
});

