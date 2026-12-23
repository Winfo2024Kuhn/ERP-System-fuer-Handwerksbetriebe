import { describe, expect, it } from 'vitest';
import { formatOptionen, formatVon, mitFormat } from './formate';
import { testRegel } from './nummernTestdaten';

describe('formatOptionen', () => {
    it('bietet bei Aufträgen und Anfragen zuerst „wie bisher“, bei Dokumenten das bisherige Format', () => {
        expect(formatOptionen('AUFTRAG', 2026)[0]).toEqual({ value: 'STANDARD', label: 'Wie bisher (2026/11/09600)' });
        expect(formatOptionen('ANFRAGE', 2026)[0]).toEqual({ value: 'STANDARD', label: 'Keine eigene Nummer (wie bisher)' });
        const dokument = formatOptionen('DOKUMENT', 2026).map((o) => o.value);
        expect(dokument).toContain('BISHER');
        expect(dokument).not.toContain('STANDARD');
        expect(formatOptionen('AUFTRAG', 2026).map((o) => o.value)).not.toContain('BISHER');
    });

    it('hat in allen Bereichen „Kunde im Jahr + laufende Zahl“ und als Letztes das eigene Muster', () => {
        for (const bereich of ['AUFTRAG', 'DOKUMENT', 'ANFRAGE'] as const) {
            const optionen = formatOptionen(bereich, 2026);
            expect(optionen).toContainEqual({ value: 'KUNDE_IM_JAHR', label: 'Kunde im Jahr + laufende Zahl (2026/11/09600)' });
            expect(optionen.at(-1)).toEqual({ value: 'EIGEN', label: 'Eigenes Muster' });
        }
    });
});

describe('formatVon', () => {
    it('erkennt Auslieferung, fertige Formate und eigenes Muster', () => {
        expect(formatVon(testRegel('AUFTRAG'))).toBe('STANDARD');
        expect(formatVon(testRegel('DOKUMENT'))).toBe('BISHER');
        expect(formatVon(testRegel('AUFTRAG', { format: 'MUSTER', muster: '{JJJJ}-{NR:4}', zaehltNeu: 'JAHR' }))).toBe('JAHR');
        // Gleiches Muster, andere Zählweise: kein fertiges Format mehr.
        expect(formatVon(testRegel('AUFTRAG', { format: 'MUSTER', muster: '{JJJJ}-{NR:4}', zaehltNeu: 'NIE' }))).toBe('EIGEN');
        // Das bisherige Dokumentformat ist nur bei Dokumenten ein fertiges.
        expect(formatVon(testRegel('AUFTRAG', { format: 'MUSTER', muster: '{JJJJ}/{MM}/{NR:5}', zaehltNeu: 'MONAT' }))).toBe('EIGEN');
    });
});

describe('mitFormat', () => {
    it('setzt Muster und Zählweise, Texte davor und dahinter bleiben', () => {
        const neu = mitFormat(testRegel('AUFTRAG', { praefix: 'A-', suffix: '-BS' }), 'KUNDE');
        expect(neu).toMatchObject({
            format: 'MUSTER', muster: '{JJJJ}-{KN}-{NR}', zaehltNeu: 'JAHR', zaehltJe: 'KUNDE', ersteZahl: 1, praefix: 'A-', suffix: '-BS',
        });
        expect(formatVon(neu)).toBe('KUNDE');
    });

    it('stellt „Folgedokumente übernehmen“ bei neuem Format an, beim bisherigen aus, beim eigenen Muster bleibt es', () => {
        const neu = mitFormat(testRegel('DOKUMENT'), 'JAHR');
        expect(neu.folgedokumenteUebernehmen).toBe(true);
        expect(mitFormat(neu, 'BISHER').folgedokumenteUebernehmen).toBe(false);
        expect(mitFormat(neu, 'EIGEN').folgedokumenteUebernehmen).toBe(true);
        expect(mitFormat(testRegel('AUFTRAG'), 'JAHR').folgedokumenteUebernehmen).toBe(false);
    });

    it('füllt beim Wechsel von „Wie bisher“ auf eigenes Muster das heutige Auftrags-Schema vor', () => {
        expect(mitFormat(testRegel('AUFTRAG'), 'EIGEN')).toMatchObject({
            format: 'MUSTER', muster: '{JJJJ}/{MM}/{KJ:3}{NR:2}', zaehltNeu: 'JAHR', zaehltJe: 'KUNDE', ersteZahl: 0,
        });
        expect(mitFormat(testRegel('ANFRAGE'), 'EIGEN')).toMatchObject({ format: 'MUSTER', muster: '{JJJJ}-{NR:4}', zaehltNeu: 'JAHR' });
    });

    it('lässt ein vorhandenes Muster beim Wechsel auf „Eigenes Muster“ stehen', () => {
        expect(mitFormat(testRegel('DOKUMENT'), 'EIGEN')).toEqual(testRegel('DOKUMENT'));
    });
});
