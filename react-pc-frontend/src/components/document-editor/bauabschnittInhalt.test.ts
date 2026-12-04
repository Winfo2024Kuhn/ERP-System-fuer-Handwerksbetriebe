/**
 * Vitest-Suite fuer die Zusammenfassung eines zugeklappten Bauabschnitts.
 *
 * DSGVO: ausschliesslich Dummy-Daten.
 */
import { describe, expect, it } from 'vitest';
import { inhaltKurz, mehrzahl } from './bauabschnittInhalt';
import type { DocBlock } from './types';

const leistung = (id: string): DocBlock => ({ id, type: 'SERVICE', title: 'Träger', quantity: 1, unit: 'Stk', price: 10 });
const text = (id: string): DocBlock => ({ id, type: 'TEXT', content: '<p>Hinweis</p>' });

describe('mehrzahl', () => {
    it('nimmt bei 1 die Einzahl, sonst die Mehrzahl', () => {
        expect(mehrzahl(1, 'Leistung', 'Leistungen')).toBe('1 Leistung');
        expect(mehrzahl(0, 'Leistung', 'Leistungen')).toBe('0 Leistungen');
        expect(mehrzahl(3, 'Leistung', 'Leistungen')).toBe('3 Leistungen');
    });
});

describe('inhaltKurz', () => {
    it('nennt nur Leistungen, wenn keine Textbausteine drin sind', () => {
        expect(inhaltKurz([leistung('a'), leistung('b')])).toBe('2 Leistungen');
    });

    it('nennt beides getrennt', () => {
        expect(inhaltKurz([leistung('a'), text('t1'), text('t2')])).toBe('1 Leistung, 2 Textbausteine');
    });

    it('nennt nur Textbausteine, wenn keine Leistung drin ist', () => {
        expect(inhaltKurz([text('t1')])).toBe('1 Textbaustein');
    });

    it('sagt bei leerem Abschnitt „0 Leistungen“', () => {
        expect(inhaltKurz([])).toBe('0 Leistungen');
    });
});
