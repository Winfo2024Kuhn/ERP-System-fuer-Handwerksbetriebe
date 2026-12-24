import { describe, expect, it } from 'vitest';
import { alleThemen, loeseThemaAuf, type ThemenGruppe } from './themen';

const GRUPPEN: ThemenGruppe[] = [
    { eintraege: [{ id: 'start', label: 'Start' }] },
    { titel: 'Steuerbüro', eintraege: [{ id: 'datev', label: 'DATEV' }] },
];

describe('themen', () => {
    it('reiht die Themen aller Gruppen hintereinander', () => {
        expect(alleThemen(GRUPPEN).map((t) => t.id)).toEqual(['start', 'datev']);
    });

    it('nimmt ein bekanntes Thema, sonst das erste', () => {
        expect(loeseThemaAuf(GRUPPEN, 'datev')).toBe('datev');
        expect(loeseThemaAuf(GRUPPEN, 'gibtsnicht')).toBe('start');
        expect(loeseThemaAuf(GRUPPEN, undefined)).toBe('start');
    });
});
