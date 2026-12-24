import { describe, expect, it } from 'vitest';
import { alleThemen } from '../../../themen/themen';
import { testRegel } from './nummernTestdaten';
import { bereichVon, nummernThemen } from './nummernThemen';

describe('nummernThemen', () => {
    it('hat je Bereich ein Thema mit dem gewählten Format und das Protokoll', () => {
        const themen = alleThemen(nummernThemen([testRegel('AUFTRAG'), testRegel('DOKUMENT'), testRegel('ANFRAGE')], 1, 2026));
        expect(themen.map(t => [t.id, t.label, t.stand])).toEqual([
            ['auftraege', 'Aufträge', 'Wie bisher (2026/11/09600)'],
            ['dokumente', 'Dokumente', 'Bisheriges Format (2026/11/00042)'],
            ['anfragen', 'Anfragen', 'Keine eigene Nummer (wie bisher)'],
            ['protokoll', 'Protokoll der Änderungen', '1 Änderung'],
        ]);
    });

    it('lässt nur den Stand weg, wenn nichts geladen ist', () => {
        expect(alleThemen(nummernThemen(null, null, 2026)).map(t => t.stand)).toEqual([undefined, undefined, undefined, undefined]);
        expect(alleThemen(nummernThemen(null, 0, 2026)).at(-1)?.stand).toBe('noch keine');
    });

    it('findet den Bereich zu einem Thema', () => {
        expect(bereichVon('dokumente')).toBe('DOKUMENT');
        expect(bereichVon('protokoll')).toBeNull();
    });
});
