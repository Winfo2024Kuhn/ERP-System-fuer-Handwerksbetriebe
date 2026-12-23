import { describe, expect, it } from 'vitest';
import { anfrageNummern, anfrageNummernText } from './anfrageNummern';

describe('anfrageNummern', () => {
    it('zeigt ohne eigene Anfragenummer die Angebotsnummer wie bisher, ohne Zusatz', () => {
        expect(anfrageNummernText({ anfragesnummer: 'AG-2026/12/00043' })).toBe('AG-2026/12/00043');
        expect(anfrageNummernText({ anfragesnummer: 'AG-2026/12/00043', anfragenummer: null })).toBe('AG-2026/12/00043');
    });

    it('beschriftet beide, wenn beide da sind', () => {
        expect(anfrageNummern({ anfragenummer: 'ANF-7', anfragesnummer: 'AG-43' })).toEqual([
            { bezeichnung: 'Anfragenummer', nummer: 'ANF-7' },
            { bezeichnung: 'Angebotsnummer', nummer: 'AG-43' },
        ]);
        expect(anfrageNummernText({ anfragenummer: 'ANF-7', anfragesnummer: 'AG-43' })).toBe('Anfragenummer ANF-7 · Angebotsnummer AG-43');
    });

    it('nur die eigene Nummer steht allein, ohne Nummer bleibt der Text leer', () => {
        expect(anfrageNummernText({ anfragenummer: 'ANF-7' })).toBe('ANF-7');
        expect(anfrageNummern({})).toEqual([]);
        expect(anfrageNummernText({})).toBe('');
    });
});
