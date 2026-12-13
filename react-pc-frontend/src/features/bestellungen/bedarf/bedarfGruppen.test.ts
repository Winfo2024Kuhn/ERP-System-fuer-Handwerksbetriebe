/** Gruppierung der offenen Bestellungen je Lieferant. DSGVO: nur Dummy-Daten. */
import { describe, expect, it } from 'vitest';
import { formatKg, gesamtKilogramm, gruppiereNachLieferant, projektAnzahl } from './bedarfGruppen';
import type { Bestellung } from './bedarfTypen';

const pos = (teil: Partial<Bestellung>): Bestellung => ({ id: 1, artikelId: 1, stueckzahl: 1, bestellt: false, ...teil });

describe('gruppiereNachLieferant', () => {
    it('fasst je Lieferant zusammen und sortiert nach Name', () => {
        const gruppen = gruppiereNachLieferant([
            pos({ id: 1, lieferantId: 2, lieferantName: 'Zinkerei Muster' }),
            pos({ id: 2, lieferantId: 1, lieferantName: 'Ähren Stahl' }),
            pos({ id: 3, lieferantId: 2, lieferantName: 'Zinkerei Muster' }),
        ]);
        expect(gruppen.map(g => g.lieferantName)).toEqual(['Ähren Stahl', 'Zinkerei Muster']);
        expect(gruppen[1]).toMatchObject({ lieferantId: 2 });
        expect(gruppen[1].items.map(b => b.id)).toEqual([1, 3]);
    });

    it('gruppiert ohne Lieferant-ID nach Namen, ohne Namen als „Ohne Lieferant“', () => {
        const gruppen = gruppiereNachLieferant([
            pos({ id: 1, lieferantName: 'Max Mustermann Metall' }),
            pos({ id: 2, lieferantName: 'max mustermann metall' }),
            pos({ id: 3 }),
        ]);
        expect(gruppen).toHaveLength(2);
        expect(gruppen.find(g => g.lieferantName === 'Ohne Lieferant')).toMatchObject({ lieferantId: null });
        expect(gruppen.find(g => g.lieferantName === 'Max Mustermann Metall')!.items).toHaveLength(2);
    });

    it('liefert für eine leere Liste keine Gruppen', () => {
        expect(gruppiereNachLieferant([])).toEqual([]);
    });
});

describe('Kennzahlen einer Gruppe', () => {
    it('summiert Kilogramm und zählt verschiedene Projekte', () => {
        const items = [pos({ kilogramm: 1.5, projektId: 4 }), pos({ kilogramm: 2, projektId: 4 }), pos({ projektId: 5 }), pos({})];
        expect(gesamtKilogramm(items)).toBe(3.5);
        expect(projektAnzahl(items)).toBe(2);
    });

    it('formatiert Kilogramm deutsch mit zwei Nachkommastellen', () => {
        expect(formatKg(1234.5)).toBe('1.234,50');
    });
});
