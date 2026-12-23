import { describe, expect, it } from 'vitest';
import { baueLieferantenJahreDaten, baueTopLieferantenDaten, findeZusatzLieferant } from './lieferantenDaten';

const LIEFERANTEN = Array.from({ length: 12 }, (_, i) => ({ name: `Lieferant ${i + 1}`, bestellungen: 1, netto: 1_200 - i * 100 }));

describe('baueLieferantenJahreDaten', () => {
    it('sortiert die Jahre aufsteigend, ohne die Eingabe zu ändern', () => {
        const eingabe = [{ jahr: 2026, bestellungen: 30, netto: 52 }, { jahr: 2024, bestellungen: 18, netto: 31 }];
        const daten = baueLieferantenJahreDaten(eingabe)!;
        expect(daten.labels).toEqual(['2024', '2026']);
        expect(daten.datasets.map(d => [d.type, d.data])).toEqual([['bar', [18, 30]], ['line', [31, 52]]]);
        expect(eingabe[0].jahr).toBe(2026);
    });

    it('gibt ohne Jahre nichts zurück', () => expect(baueLieferantenJahreDaten([])).toBeNull());
});

describe('findeZusatzLieferant', () => {
    it.each([null, 1, 10, 13])('Platz %s ist kein Zusatz-Lieferant', rang => {
        expect(findeZusatzLieferant(LIEFERANTEN, rang)).toBeNull();
    });

    it('liefert den Lieferanten hinter den Top 10 mit seinem Platz', () => {
        expect(findeZusatzLieferant(LIEFERANTEN, 11)).toEqual({ name: 'Lieferant 11', bestellungen: 1, netto: 200, rang: 11 });
    });
});

describe('baueTopLieferantenDaten', () => {
    it('zeigt nur die ersten zehn', () => {
        const daten = baueTopLieferantenDaten(LIEFERANTEN, null)!;
        expect(daten.labels).toHaveLength(10);
        expect(daten.datasets).toHaveLength(1);
        expect(baueTopLieferantenDaten([], null)).toBeNull();
    });

    it('hängt den Zusatz-Lieferanten als eigenen Datensatz an', () => {
        const daten = baueTopLieferantenDaten(LIEFERANTEN, findeZusatzLieferant(LIEFERANTEN, 12))!;
        expect(daten.labels.at(-1)).toBe('Lieferant 12');
        expect(daten.datasets[0].data).toHaveLength(11);
        expect(daten.datasets[0].data.at(-1)).toBeNull();
        expect(daten.datasets[1].label).toBe('Lieferant 12 (Platz 12)');
        expect(daten.datasets[1].data).toEqual([...Array<null>(10).fill(null), 100]);
    });
});
