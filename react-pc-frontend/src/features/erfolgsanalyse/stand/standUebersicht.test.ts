import { describe, expect, it } from 'vitest';
import { bleibtUebrigBisMonat, standUebersicht } from './standUebersicht';
import type { MonatsumsatzDto } from '../erfolgsanalyseTypen';

function monatMit(monat: number, werte: Partial<MonatsumsatzDto> = {}): MonatsumsatzDto {
    return {
        monat, letztesJahr: 0, diesesJahr: 0, lieferantenkosten: 0, lieferantenkostenVorjahr: 0, belegausgaben: 0, belegausgabenVorjahr: 0, kundenabzuege: 0, kundenabzuegeVorjahr: 0,
        lohnkosten: 0, lohnkostenVorjahr: 0, festeKosten: 0, festeKostenVorjahr: 0, ...werte,
    };
}

const JAHR = [
    monatMit(10, { diesesJahr: 10_000, lieferantenkosten: 2_000, lohnkosten: 3_000, festeKosten: 1_000 }),
    monatMit(11, { diesesJahr: 20_000, lieferantenkosten: 4_000, lohnkosten: 3_000, festeKosten: 1_000 }),
    monatMit(12, { diesesJahr: 0, festeKosten: 1_000 }),
];

describe('standUebersicht', () => {
    it('zeigt im laufenden Jahr ohne Monatswahl den aktuellen Monat und das Jahr bis heute', () => {
        const stand = standUebersicht(JAHR, { jahr: 2026, monat: null, heute: new Date(2026, 10, 20) });

        expect(stand.monatTitel).toBe('November');
        expect(stand.jahrTitel).toBe('bis heute (2026)');
        expect(stand.monat.netto).toBeCloseTo(20_000);
        expect(stand.monat.bleibtUebrig).toBeCloseTo(12_000);
        expect(stand.bisHeute.festeKosten).toBeCloseTo(2_000);
        expect(stand.bisHeute.bleibtUebrig).toBeCloseTo(30_000 - 6_000 - 6_000 - 2_000);
    });

    it('nimmt den gewählten Monat für die erste Spalte', () => {
        const stand = standUebersicht(JAHR, { jahr: 2026, monat: 10, heute: new Date(2026, 10, 20) });

        expect(stand.monatTitel).toBe('Oktober');
        expect(stand.monat.einkauf).toBeCloseTo(2_000);
    });

    it('zeigt für ein abgeschlossenes Jahr Dezember und das ganze Jahr', () => {
        const stand = standUebersicht(JAHR, { jahr: 2025, monat: null, heute: new Date(2026, 0, 5) });

        expect(stand.monatTitel).toBe('Dezember');
        expect(stand.jahrTitel).toBe('ganzes Jahr (2025)');
        expect(stand.bisHeute.festeKosten).toBeCloseTo(3_000);
    });

    it('zeigt ohne Lohnrecht weder Löhne noch was übrig bleibt', () => {
        const stand = standUebersicht([monatMit(1, { diesesJahr: 1_000, lohnkosten: null })], { jahr: 2026, monat: 1, heute: new Date(2026, 0, 5) });

        expect(stand.monat.loehne).toBeNull();
        expect(stand.monat.bleibtUebrig).toBeNull();
    });
});

describe('bleibtUebrigBisMonat', () => {
    it('rechnet, was laut Programm übrig bleibt, von Januar bis zum Monat der Steuerberater-Auswertung', () => {
        // Oktober: 10.000 − 2.000 − 3.000 − 1.000 = 4.000; November: 20.000 − 4.000 − 3.000 − 1.000 = 12.000; Dezember zählt nicht.
        expect(bleibtUebrigBisMonat(JAHR, 11)).toBe(16_000);
        expect(bleibtUebrigBisMonat(JAHR, 10)).toBe(4_000);
    });

    it('liefert ohne Lohnrecht null, weil „Bleibt übrig“ dann nicht feststeht', () => {
        expect(bleibtUebrigBisMonat([monatMit(1, { lohnkosten: null })], 1)).toBeNull();
    });
});
