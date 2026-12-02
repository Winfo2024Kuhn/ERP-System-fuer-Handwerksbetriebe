import { describe, expect, it } from 'vitest';
import { anteilText } from './anteilText';

describe('anteilText', () => {
    it('zeigt Anteil und Betrag, soweit bekannt', () => {
        expect(anteilText({ prozent: 100, berechneterBetrag: 29.51 })).toBe('100 % · 29,51 €');
        expect(anteilText({ prozent: 33.5, berechneterBetrag: undefined })).toBe('33,5 %');
        expect(anteilText({ prozent: undefined as unknown as number, berechneterBetrag: 12 })).toBe('12,00 €');
    });
});
