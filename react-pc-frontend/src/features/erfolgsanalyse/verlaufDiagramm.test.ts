import { describe, expect, it } from 'vitest';
import { baueVerlaufDaten } from './verlaufDiagramm';
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

const monat = (m: number, lohnkosten: number | null, diesesJahr = 10_000, festeKosten = 0, belegausgaben = 0): MonatsumsatzDto => ({
    monat: m, letztesJahr: 5_000, diesesJahr, lieferantenkosten: 1_000, lieferantenkostenVorjahr: 0,
    belegausgaben, belegausgabenVorjahr: 0, kundenabzuege: 0, kundenabzuegeVorjahr: 0,
    lohnkosten, lohnkostenVorjahr: lohnkosten, festeKosten, festeKostenVorjahr: 0,
});

describe('baueVerlaufDaten', () => {
    it('gibt ohne Monate nichts zurück', () => {
        expect(baueVerlaufDaten([])).toBeNull();
    });

    it('sortiert nach Monat und rechnet die „Bleibt übrig“-Linie aus echtem Geld', () => {
        const daten = baueVerlaufDaten([monat(2, 3_000), monat(1, 2_000)])!;

        expect(daten.labels).toEqual(['Januar', 'Februar']);
        expect(daten.datasets.map(d => d.label)).toEqual(['Umsatz netto dieses Jahr', 'Umsatz netto letztes Jahr', 'Bleibt übrig', 'Einkauf']);
        const bleibtUebrig = daten.datasets.find(d => d.label === 'Bleibt übrig')!;
        expect(bleibtUebrig.data).toEqual([expect.closeTo(7_000), expect.closeTo(6_000)]);
        expect(daten.mitBleibtUebrig).toBe(true);
    });

    it('lässt die „Bleibt übrig“-Linie weg, wenn die Lohnzahlen nicht sichtbar sind', () => {
        const daten = baueVerlaufDaten([monat(1, null), monat(2, null)])!;

        expect(daten.datasets.map(d => d.label)).toEqual(['Umsatz netto dieses Jahr', 'Umsatz netto letztes Jahr', 'Einkauf']);
        expect(daten.mitBleibtUebrig).toBe(false);
    });

    it('zieht Kassenbons und Barausgaben ab, ohne eigene Linie', () => {
        const daten = baueVerlaufDaten([monat(1, 2_000, 10_000, 0, 80)])!;

        expect(daten.datasets).toHaveLength(4);
        expect(daten.datasets.find(d => d.label === 'Bleibt übrig')!.data).toEqual([expect.closeTo(6_920)]);
    });

    it('zieht feste Kosten ab und lässt künftige Monate leer', () => {
        const daten = baueVerlaufDaten([monat(1, 2_000, 10_000, 500), monat(2, 0, 0, 500)], 1)!;

        const bleibtUebrig = daten.datasets.find(d => d.label === 'Bleibt übrig')!;
        expect(bleibtUebrig.data).toEqual([expect.closeTo(6_500), null]);
    });
});
