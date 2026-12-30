import { describe, expect, it } from 'vitest';
import { hinweisText, lieferscheinName, mengeText, STAENDE } from './stand';

describe('Texte der Lieferung', () => {
    it('hat für jeden Stand Text und Symbol', () => {
        expect(Object.fromEntries(Object.entries(STAENDE).map(([wert, s]) => [wert, s.text]))).toEqual({
            REKLAMATION_OFFEN: 'Reklamation offen', NICHT_KONTROLLIERT: 'Noch nicht kontrolliert', GEKLAERT: 'Geklärt', TEILLIEFERUNG: 'Teillieferung', IN_ORDNUNG: 'In Ordnung',
        });
        expect(Object.values(STAENDE).every(s => s.symbol)).toBe(true);
    });

    it('nennt den Lieferschein mit Nummer und Datum', () => {
        expect(lieferscheinName({ nummer: '4711', datum: '2026-12-01' })).toBe('Lieferschein 4711 vom 01.12.2026');
        expect(lieferscheinName({ nummer: null, datum: null })).toBe('Lieferschein ohne Nummer');
    });

    it('schreibt Mengen deutsch und Unbekanntes als Strich', () => {
        expect(mengeText(1234.5, 'kg')).toBe('1.234,5\u00a0kg');
        expect(mengeText(null, 'kg')).toBe('–');
        expect(mengeText(3, null)).toBe('3');
    });

    it('verschweigt einen unbekannten Hinweis nicht', () => {
        expect(hinweisText('NOCH_OFFEN')).toEqual({ text: 'Rest kommt noch', wichtig: false });
        expect(hinweisText('GIBT_ES_NICHT')).toEqual({ text: 'Bitte prüfen', wichtig: true });
        expect(hinweisText(null)).toBeNull();
    });
});
