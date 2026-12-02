import { describe, expect, it } from 'vitest';
import type { LieferantDokument, LieferantDokumentTyp } from '../../../types';
import { gruppiereDokumente, passtZurSuche } from './dokumentGruppen';

function dok(id: number, typ: LieferantDokumentTyp, nummer: string, extra: Partial<LieferantDokument> = {}): LieferantDokument {
    return {
        id, typ, originalDateiname: `${nummer}.pdf`, uploadDatum: '2026-09-01T10:00:00',
        geschaeftsdaten: { dokumentNummer: nummer, dokumentDatum: '2026-09-01', betragBrutto: id * 10 },
        projektAnteile: [], verknuepfteDokumente: [], ...extra,
    };
}

describe('gruppiereDokumente', () => {
    it('fasst verknüpfte Belege zu einer Kette zusammen, Rechnung gibt Nummer und Betrag', () => {
        const ls = dok(1, 'LIEFERSCHEIN', 'LS-1');
        const re = dok(2, 'RECHNUNG', 'RE-2', { verknuepfteDokumente: [{ id: 1, typ: 'LIEFERSCHEIN' }] });
        const einzel = dok(3, 'SONSTIG', 'SO-3');

        const { ketten, einzelDokumente } = gruppiereDokumente([re, einzel, ls], 'datum', 'desc');

        expect(ketten).toHaveLength(1);
        expect(ketten[0]).toMatchObject({ hauptDokumentNummer: 'RE-2', gesamtBetrag: 20 });
        expect(ketten[0].dokumente.map(d => d.id)).toEqual([1, 2]);
        expect(einzelDokumente.map(d => d.id)).toEqual([3]);
    });

    it('sortiert Einzeldokumente nach Nummer mit Zahlen in natürlicher Reihenfolge', () => {
        const liste = [dok(1, 'SONSTIG', 'B-10'), dok(2, 'SONSTIG', 'B-9'), dok(3, 'SONSTIG', 'A-1')];
        expect(gruppiereDokumente(liste, 'nummer', 'asc').einzelDokumente.map(d => d.id)).toEqual([3, 2, 1]);
        expect(gruppiereDokumente(liste, 'betrag', 'desc').einzelDokumente.map(d => d.id)).toEqual([3, 2, 1]);
    });
});

describe('passtZurSuche', () => {
    it('findet Nummer, Betrag mit Komma, deutsches Datum und Belegart', () => {
        const d = dok(4, 'RECHNUNG', '0008882419', { geschaeftsdaten: { dokumentNummer: '0008882419', dokumentDatum: '2026-09-02', betragBrutto: 35.9 } });
        expect(passtZurSuche(d, '88824')).toBe(true);
        expect(passtZurSuche(d, '35,90')).toBe(true);
        expect(passtZurSuche(d, '02.09.2026')).toBe(true);
        expect(passtZurSuche(d, 'rechnung')).toBe(true);
        expect(passtZurSuche(d, 'lieferschein')).toBe(false);
    });
});
