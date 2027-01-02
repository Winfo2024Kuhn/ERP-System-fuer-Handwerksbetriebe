import { describe, expect, it } from 'vitest';
import { berechneErfolg, bleibtUebrigJeMonat, letzterGezaehlterMonat } from './erfolgsRechnung';
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

function monatMit(monat: number, werte: Partial<MonatsumsatzDto> = {}): MonatsumsatzDto {
    return {
        monat,
        letztesJahr: 0,
        diesesJahr: 0,
        lieferantenkosten: 0,
        lieferantenkostenVorjahr: 0,
        belegausgaben: 0,
        belegausgabenVorjahr: 0,
        kundenabzuege: 0,
        kundenabzuegeVorjahr: 0,
        lohnkosten: 0,
        lohnkostenVorjahr: 0,
        festeKosten: 0,
        festeKostenVorjahr: 0,
        ...werte,
    };
}

describe('berechneErfolg', () => {
    it('übernimmt den Umsatz netto vom Server, ohne pauschal 19 % herauszurechnen', () => {
        const erfolg = berechneErfolg([
            monatMit(3, { diesesJahr: 1_000 }),
            monatMit(4, { diesesJahr: -100 }),
        ], null);

        expect(erfolg.netto).toBe(900);
        expect(erfolg).not.toHaveProperty('brutto');
        expect(erfolg).not.toHaveProperty('mwst');
    });

    it('rechnet „Bleibt übrig“ = Umsatz netto − Eingangsrechnungen − gezahlte Löhne (ohne feste Kosten)', () => {
        const maerz = monatMit(3, { diesesJahr: 20_000, lieferantenkosten: 6_000, lohnkosten: 4_000 });

        const erfolg = berechneErfolg([maerz], null);

        expect(erfolg.netto).toBeCloseTo(20_000);
        expect(erfolg.einkauf).toBeCloseTo(6_000);
        expect(erfolg.loehne).toBeCloseTo(4_000);
        expect(erfolg.ausgaben).toBeCloseTo(10_000);
        expect(erfolg.bleibtUebrig).toBeCloseTo(10_000);
    });

    it('zieht Skonto und Nachlässe von „Bleibt übrig“ ab, Umsatz und Ausgaben bleiben', () => {
        const monate = [
            monatMit(3, { diesesJahr: 20_000, kundenabzuege: 400, lieferantenkosten: 6_000, lohnkosten: 4_000 }),
            monatMit(4, { diesesJahr: 1_000, kundenabzuege: 20 }),
        ];
        expect(berechneErfolg(monate, null)).toMatchObject({ netto: 21_000, kundenabzuege: 420, ausgaben: 10_000, bleibtUebrig: 10_580 });
        expect(bleibtUebrigJeMonat(monate)).toEqual([9_600, 980]);
    });

    it('summiert übers ganze Jahr, wenn kein Monat gewählt ist', () => {
        const erfolg = berechneErfolg([
            monatMit(1, { diesesJahr: 10_000, lieferantenkosten: 1_000, lohnkosten: 2_000 }),
            monatMit(2, { diesesJahr: 10_000, lieferantenkosten: 500, lohnkosten: 2_500 }),
        ], null);

        expect(erfolg.netto).toBeCloseTo(20_000);
        expect(erfolg.einkauf).toBeCloseTo(1_500);
        expect(erfolg.loehne).toBeCloseTo(4_500);
        expect(erfolg.bleibtUebrig).toBeCloseTo(14_000);
    });

    it('nimmt bei gewähltem Monat nur diesen Monat', () => {
        const erfolg = berechneErfolg([
            monatMit(1, { diesesJahr: 10_000, lieferantenkosten: 1_000, lohnkosten: 2_000 }),
            monatMit(2, { diesesJahr: 2_000, lieferantenkosten: 500, lohnkosten: 300 }),
        ], 2);

        expect(erfolg.netto).toBeCloseTo(2_000);
        expect(erfolg.bleibtUebrig).toBeCloseTo(1_200);
    });

    it('zeigt ohne Lohnzahlen (kein Lohnrecht) weder Löhne noch Ausgaben noch „Bleibt übrig“', () => {
        const erfolg = berechneErfolg([
            monatMit(1, { diesesJahr: 10_000, lieferantenkosten: 1_000, lohnkosten: 2_000 }),
            monatMit(2, { diesesJahr: 10_000, lieferantenkosten: 1_000, lohnkosten: null }),
        ], null);

        expect(erfolg.einkauf).toBeCloseTo(2_000);
        expect(erfolg.loehne).toBeNull();
        expect(erfolg.ausgaben).toBeNull();
        expect(erfolg.bleibtUebrig).toBeNull();
    });

    it('liefert ohne Monate lauter Nullen', () => {
        const erfolg = berechneErfolg([], null);
        expect(erfolg).toEqual({
            netto: 0, einkauf: 0, belegausgaben: 0, kundenabzuege: 0, loehne: 0, festeKosten: 0, ausgaben: 0, bleibtUebrig: 0,
        });
    });
});

describe('berechneErfolg mit festen Kosten', () => {
    it('zieht die festen Kosten von „Bleibt übrig“ ab und zählt sie zu den Ausgaben', () => {
        const erfolg = berechneErfolg([
            monatMit(3, { diesesJahr: 20_000, lieferantenkosten: 6_000, lohnkosten: 4_000, festeKosten: 1_500 }),
        ], null);

        expect(erfolg.festeKosten).toBeCloseTo(1_500);
        expect(erfolg.ausgaben).toBeCloseTo(11_500);
        expect(erfolg.bleibtUebrig).toBeCloseTo(8_500);
    });

    it('rechnet ohne sichtbare feste Kosten (null) wie mit 0 und meldet sie als nicht sichtbar', () => {
        const erfolg = berechneErfolg([
            monatMit(3, { diesesJahr: 20_000, lieferantenkosten: 6_000, lohnkosten: 4_000, festeKosten: null }),
        ], null);

        expect(erfolg.festeKosten).toBeNull();
        expect(erfolg.ausgaben).toBeCloseTo(10_000);
        expect(erfolg.bleibtUebrig).toBeCloseTo(10_000);
    });

    it('zählt im Jahr nur die Monate bis zum letzten gezählten Monat', () => {
        const monate = [
            monatMit(1, { diesesJahr: 10_000, festeKosten: 1_000 }),
            monatMit(2, { diesesJahr: 10_000, festeKosten: 1_000 }),
            monatMit(3, { festeKosten: 1_000 }),
        ];

        const bisFebruar = berechneErfolg(monate, null, 2);

        expect(bisFebruar.festeKosten).toBeCloseTo(2_000);
        expect(bisFebruar.bleibtUebrig).toBeCloseTo(18_000);
        expect(berechneErfolg(monate, 3, 2).festeKosten).toBeCloseTo(1_000);
    });
});

describe('berechneErfolg mit Kassenbons & Barausgaben', () => {
    it('zählt sie als eigenen Posten zu den Ausgaben und zieht sie von „Bleibt übrig“ ab', () => {
        const erfolg = berechneErfolg([
            monatMit(3, { diesesJahr: 20_000, lieferantenkosten: 6_000, belegausgaben: 500, lohnkosten: 4_000, festeKosten: 1_000 }),
        ], null);

        expect(erfolg.einkauf).toBeCloseTo(6_000);
        expect(erfolg.belegausgaben).toBeCloseTo(500);
        expect(erfolg.ausgaben).toBeCloseTo(11_500);
        expect(erfolg.bleibtUebrig).toBeCloseTo(8_500);
    });

    it('zählt 0, wenn der Server das Feld nicht liefert', () => {
        const ohneFeld = { ...monatMit(3, { diesesJahr: 1_000 }), belegausgaben: undefined } as unknown as MonatsumsatzDto;

        expect(berechneErfolg([ohneFeld], null)).toMatchObject({ belegausgaben: 0, bleibtUebrig: 1_000 });
        expect(bleibtUebrigJeMonat([ohneFeld])).toEqual([1_000]);
    });

    it('bleibt auch ohne Lohnzahlen sichtbar', () => {
        const erfolg = berechneErfolg([monatMit(3, { belegausgaben: 80, lohnkosten: null })], null);

        expect(erfolg.belegausgaben).toBeCloseTo(80);
        expect(erfolg.ausgaben).toBeNull();
    });
});

describe('letzterGezaehlterMonat', () => {
    const heute = new Date(2026, 11, 8);

    it('nimmt im laufenden Jahr den aktuellen Monat, früher das ganze Jahr, später keinen', () => {
        expect(letzterGezaehlterMonat(2026, heute)).toBe(12);
        expect(letzterGezaehlterMonat(2026, new Date(2026, 4, 31))).toBe(5);
        expect(letzterGezaehlterMonat(2025, heute)).toBe(12);
        expect(letzterGezaehlterMonat(2027, heute)).toBe(0);
    });
});

describe('bleibtUebrigJeMonat', () => {
    it('zieht je Monat Kassenbons und Barausgaben ab', () => {
        expect(bleibtUebrigJeMonat([
            monatMit(1, { diesesJahr: 10_000, lieferantenkosten: 1_000, belegausgaben: 80, lohnkosten: 2_000 }),
        ])).toEqual([expect.closeTo(6_920)]);
    });

    it('zieht je Monat die festen Kosten ab und lässt Monate nach dem letzten gezählten leer', () => {
        expect(bleibtUebrigJeMonat([
            monatMit(1, { diesesJahr: 10_000, lieferantenkosten: 1_000, lohnkosten: 2_000, festeKosten: 500 }),
            monatMit(2, { festeKosten: 500 }),
        ], 1)).toEqual([expect.closeTo(6_500), null]);
    });

    it('rechnet je Monat Netto − Eingangsrechnungen − Löhne, ohne Lohnzahl null', () => {
        expect(bleibtUebrigJeMonat([
            monatMit(3, { diesesJahr: 20_000, lieferantenkosten: 6_000, lohnkosten: 4_000 }),
            monatMit(4, { diesesJahr: 10_000, lieferantenkosten: 1_000, lohnkosten: null }),
        ])).toEqual([expect.closeTo(10_000), null]);
    });
});

