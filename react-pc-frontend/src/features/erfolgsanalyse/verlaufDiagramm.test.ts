import { describe, expect, it } from 'vitest';
import { baueVerlaufDaten } from './verlaufDiagramm';
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

const monat = (m: number, lohnkosten: number | null, diesesJahr = 10_000, festeKosten = 0): MonatsumsatzDto => ({
    monat: m, letztesJahr: 5_000, diesesJahr, lieferantenkosten: 1_000, lieferantenkostenVorjahr: 0,
    lohnkosten, lohnkostenVorjahr: lohnkosten, festeKosten, festeKostenVorjahr: 0,
});

describe('baueVerlaufDaten', () => {
    it('gibt ohne Monate nichts zurück', () => {
        expect(baueVerlaufDaten([])).toBeNull();
    });

    it('sortiert nach Monat und rechnet die Gewinn-Linie aus echtem Geld', () => {
        const daten = baueVerlaufDaten([monat(2, 3_000), monat(1, 2_000)])!;

        expect(daten.labels).toEqual(['Januar', 'Februar']);
        expect(daten.datasets.map(d => d.label)).toEqual(['Umsatz netto dieses Jahr', 'Umsatz netto letztes Jahr', 'Gewinn', 'Einkauf']);
        const gewinn = daten.datasets.find(d => d.label === 'Gewinn')!;
        expect(gewinn.data).toEqual([expect.closeTo(7_000), expect.closeTo(6_000)]);
        expect(daten.mitGewinn).toBe(true);
    });

    it('lässt die Gewinn-Linie weg, wenn die Lohnzahlen nicht sichtbar sind', () => {
        const daten = baueVerlaufDaten([monat(1, null), monat(2, null)])!;

        expect(daten.datasets.map(d => d.label)).toEqual(['Umsatz netto dieses Jahr', 'Umsatz netto letztes Jahr', 'Einkauf']);
        expect(daten.mitGewinn).toBe(false);
    });

    it('zieht feste Kosten vom Gewinn ab und zeigt künftige Monate ohne Gewinn', () => {
        const daten = baueVerlaufDaten([monat(1, 2_000, 10_000, 500), monat(2, 0, 0, 500)], 1)!;

        const gewinn = daten.datasets.find(d => d.label === 'Gewinn')!;
        expect(gewinn.data).toEqual([expect.closeTo(6_500), null]);
    });
});
