import { describe, expect, it } from 'vitest';
import { berechneTrend } from './trend';

describe('berechneTrend', () => {
    it('nennt den Anstieg in Euro und Prozent', () => {
        const trend = berechneTrend(7866.67, 6666.67);
        expect(trend.richtung).toBe('hoch');
        expect(trend.text).toBe('+1.200,00 € zum Vorjahr (+18 %)');
    });

    it('nennt den Rückgang mit Minuszeichen', () => {
        const trend = berechneTrend(700, 1000);
        expect(trend.richtung).toBe('runter');
        expect(trend.text).toBe('−300,00 € zum Vorjahr (−30 %)');
    });

    it('sagt „wie im Vorjahr“ bei gleichen Kosten, auch wenn beide 0 sind', () => {
        expect(berechneTrend(500, 500)).toMatchObject({ richtung: 'gleich', text: 'wie im Vorjahr' });
        expect(berechneTrend(0, 0)).toMatchObject({ richtung: 'gleich', text: 'wie im Vorjahr' });
        expect(berechneTrend(100.004, 100)).toMatchObject({ richtung: 'gleich' });
    });

    it('sagt „im Vorjahr keine Kosten“, wenn es nichts zum Vergleichen gibt', () => {
        expect(berechneTrend(250, 0)).toMatchObject({ richtung: 'neu', text: 'im Vorjahr keine Kosten', prozent: null });
    });

    it('rechnet Prozent gegen den Betrag des Vorjahrs, auch bei Gutschriften', () => {
        const trend = berechneTrend(100, -200);
        expect(trend.richtung).toBe('hoch');
        expect(trend.prozent).toBe(150);
    });

    it('schreibt große Prozentwerte mit Tausenderpunkt', () => {
        expect(berechneTrend(1_180_000.5, 6666.67).text).toMatch(/^\+1\.173\.333,83\s€ zum Vorjahr \(\+17\.600\s%\)$/);
    });

    it('behandelt fehlende Zahlen wie 0', () => {
        expect(berechneTrend(Number.NaN, Number.NaN).richtung).toBe('gleich');
    });
});
