import { describe, expect, it } from 'vitest';
import { LEERE_ZAEHLUNG, summeVon, stueckelungVon, unterschied, zaehlHindernis } from './zaehlung';

const gezaehlt = (teil: Record<string, string>) => ({ ...LEERE_ZAEHLUNG, ...teil });

describe('Kasse zählen', () => {
    it('rechnet Scheine und Münzen ohne Rundungsfehler zusammen', () => {
        expect(summeVon(gezaehlt({ '50': '2', '0.1': '3', '0.2': '1' }))).toBe(100.5);
        expect(summeVon(gezaehlt({ '50': '1,5' }))).toBeNull();
    });

    it('schickt nur, was wirklich da liegt', () => {
        expect(stueckelungVon(gezaehlt({ '200': '2', '0.01': '7', '5': '0' }))).toEqual({ '200': 2, '0.01': 7 });
    });

    it('vergleicht mit dem Kassenbuch', () => {
        expect(unterschied(100.1, 100)).toBe(0.1);
        expect(unterschied(null, 100)).toBeNull();
    });

    it('nennt den Grund, solange die Zählung nicht fertig ist', () => {
        expect(zaehlHindernis({ anzahlen: LEERE_ZAEHLUNG, differenz: null, grund: '', beruehrt: false })).toBe('Trag zuerst ein, was in der Kasse liegt.');
        expect(zaehlHindernis({ anzahlen: gezaehlt({ '10': 'x' }), differenz: null, grund: '', beruehrt: true })).toBe('Trag nur ganze Stückzahlen ein.');
        expect(zaehlHindernis({ anzahlen: gezaehlt({ '10': '1' }), differenz: -5, grund: ' ', beruehrt: true })).toBe('Schreib dazu, woran der Unterschied liegt.');
        expect(zaehlHindernis({ anzahlen: gezaehlt({ '10': '1' }), differenz: 0, grund: '', beruehrt: true })).toBeNull();
    });
});
