import { describe, expect, it } from 'vitest';
import { baueKiBezug } from './kiBezug';

describe('baueKiBezug', () => {
    it('nimmt nur, was da ist, und trennt Empfängerlisten', () => {
        expect(baueKiBezug({ projektId: 5, kundeId: undefined, adressen: ['Max Muster <max@example.org>, b@example.org', ' ', 'B@example.org'] }))
            .toEqual({ projektId: 5, adressen: ['Max Muster <max@example.org>', 'b@example.org'] });
    });
    it('hält die Grenzen ein: höchstens 50 Adressen mit je 320 Zeichen', () => {
        const viele = Array.from({ length: 60 }, (_, i) => `a${i}@example.org`);
        const bezug = baueKiBezug({ adressen: [`${'x'.repeat(320)}@example.org`, ...viele] })!;
        expect(bezug.adressen).toHaveLength(50);
        expect(bezug.adressen![0]).toBe('a0@example.org');
    });
    it('schickt ohne Angaben nichts', () => {
        expect(baueKiBezug({ adressen: ['', '  '] })).toBeUndefined();
    });
});
