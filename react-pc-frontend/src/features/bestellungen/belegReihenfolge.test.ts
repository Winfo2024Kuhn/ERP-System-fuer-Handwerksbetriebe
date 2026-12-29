import { describe, expect, it } from 'vitest';
import type { LinienDokument } from './kettenLinieLogik';
import { SICHTBARE_BELEGE, neuesteZuerst } from './belegReihenfolge';

const dok = (id: number, typ: LinienDokument['typ'], dokumentDatum: string | null, eingangsDatum: string | null = null): LinienDokument => ({ id, typ, dokumentDatum, eingangsDatum });

describe('neuesteZuerst', () => {
    it('sortiert nach Belegdatum, ersatzweise Eingang, ohne Datum zuletzt', () => {
        const liste = [dok(1, 'ANGEBOT', '2026-09-01'), dok(2, 'SONSTIG', null), dok(3, 'WERKSTOFFZEUGNIS', null, '2026-09-20'), dok(4, 'LIEFERSCHEIN', '2026-09-10')];
        expect(neuesteZuerst(liste).map(d => d.id)).toEqual([3, 4, 1, 2]);
        expect(liste[0].id).toBe(1); // Eingabe bleibt unverändert
    });
    it('am selben Tag steht der spätere Schritt oben, sonst die höhere Id', () => {
        expect(neuesteZuerst([dok(9, 'AUFTRAGSBESTAETIGUNG', '2026-09-01'), dok(2, 'RECHNUNG', '2026-09-01'), dok(3, 'RECHNUNG', '2026-09-01')]).map(d => d.id)).toEqual([3, 2, 9]);
        expect(neuesteZuerst([dok(1, 'SONSTIG', null), dok(2, 'SONSTIG', null)]).map(d => d.id)).toEqual([2, 1]);
    });
    it('zwei Belege sind auf der geschlossenen Karte zu sehen', () => expect(SICHTBARE_BELEGE).toBe(2));
});
