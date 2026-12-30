import { describe, expect, it } from 'vitest';
import { aufklappText, beleggruppen, hauptBeleg, stufen, weitereText } from './belegAngaben';
import { beleg, ersetztDurch, VIELE_BELEGE } from './ketteBeispiele.testdaten';
import type { KetteDokument } from './ketteTypen';

const dok = (id: number, typ: KetteDokument['typ'], positionenAnzahl: number | null = 4, datum = '2026-09-20') => beleg(id, typ, `NR-${id}`, datum, { positionenAnzahl });
/** „Schritt: Id+weitere / …“, kleingeschrieben, wenn der Schritt noch offen ist. */
const kurz = (belege: KetteDokument[]) => stufen(belege).map(s => `${s.erreicht ? s.name : s.name.toLowerCase()}: ${s.zeilen.map(z => `${z.dokument.id}${z.weitere ? `+${z.weitere}` : ''}`).join(' / ')}`);

describe('stufen', () => {
    it('ein Beleg eine Zeile, zwei Belege zwei, ab drei der neueste und die Anzahl; alte Versionen zählen nicht mit', () => {
        expect(kurz([dok(1, 'AUFTRAGSBESTAETIGUNG'), dok(2, 'LIEFERSCHEIN', 4, '2026-09-22'), dok(3, 'LIEFERSCHEIN', 4, '2026-09-25'), dok(4, 'WERKSTOFFZEUGNIS')]))
            .toEqual(['angebot: ', 'Bestellt: 1', 'Geliefert: 3 / 2', 'rechnung: ']);
        expect(kurz(VIELE_BELEGE.dokumente)).toEqual(['Angebot: 3+2', 'Bestellt: 5', 'Geliefert: 8+2', 'Rechnung: 10 / 9']);
    });
    it('Gutschriften haben beim Schritt „Rechnung“ ihre eigene Zeile und zählen nicht als Rechnung', () => {
        expect(kurz([dok(1, 'RECHNUNG'), dok(2, 'RECHNUNG', 4, '2026-09-25'), dok(3, 'GUTSCHRIFT'), dok(4, 'GUTSCHRIFT', 4, '2026-09-26')])[3]).toBe('Rechnung: 2+1 / 4+1');
        expect(kurz([dok(3, 'GUTSCHRIFT')])[3]).toBe('rechnung: 3');
    });
});

describe('weitereText', () => {
    it('sagt, was der Knopf „+2“ zeigt', () => {
        expect(weitereText('LIEFERSCHEIN', 2)).toBe('2 weitere Lieferscheine anzeigen');
        expect(weitereText('RECHNUNG', 1)).toBe('1 weitere Rechnung anzeigen');
        expect(weitereText('GUTSCHRIFT', 1, true)).toBe('Bestellung zuklappen');
        expect(weitereText('GUTSCHRIFT', 1)).toBe('1 weitere Gutschrift anzeigen');
    });
});

describe('beleggruppen', () => {
    it('in der Reihenfolge des Ablaufs, je Gruppe der neueste oben; Zeugnisse und Unbekanntes unter „Sonstige Belege“', () => {
        const belege = [...VIELE_BELEGE.dokumente, dok(11, 'GUTSCHRIFT'), dok(12, 'WERKSTOFFZEUGNIS'), dok(13, 'BELEG' as never)];
        expect(beleggruppen(belege).map(g => `${g.titel}: ${g.zeilen.map(z => z.dokument.id)}`)).toEqual([
            'Angebote: 3,2,1', 'Auftragsbestätigungen: 5,4', 'Lieferscheine: 8,7,6', 'Rechnungen: 10,9', 'Gutschriften: 11', 'Sonstige Belege: 13,12',
        ]);
        expect(beleggruppen([dok(1, 'RECHNUNG')]).map(g => g.titel)).toEqual(['Rechnungen']);
    });
    it('die alte Version steht direkt unter ihrer neuen Fassung, abgelegte am Ende', () => {
        const ab = (id: number, nummer: string, datum: string, ausgeblendet = false) => beleg(id, 'AUFTRAGSBESTAETIGUNG', nummer, datum, { ausgeblendet });
        const [gruppe] = beleggruppen([ersetztDurch(ab(1, 'A', '2026-09-01'), 3), ab(2, 'B', '2026-09-05'), ab(3, 'A', '2026-09-09'), ab(4, 'C', '2026-09-20', true)]);
        expect(gruppe.zeilen.map(z => [z.dokument.id, z.alteVersion])).toEqual([[3, false], [1, true], [2, false], [4, false]]);
        // Die neuere ist abgelegt: Sie steht darunter, heißt aber nicht „Alte Version“
        expect(beleggruppen([ersetztDurch(ab(1, 'A', '2026-09-01'), 2), ab(2, 'A', '2026-09-05', true)])[0].zeilen.map(z => [z.dokument.id, z.alteVersion])).toEqual([[1, false], [2, false]]);
    });
});

describe('hauptBeleg', () => {
    it('Rechnung vor AB vor Lieferschein vor Angebot, nur mit erkannten Artikeln', () => {
        expect(hauptBeleg([dok(1, 'ANGEBOT'), dok(2, 'AUFTRAGSBESTAETIGUNG'), dok(3, 'LIEFERSCHEIN')])?.id).toBe(2);
        expect(hauptBeleg([dok(2, 'AUFTRAGSBESTAETIGUNG', 0), dok(3, 'LIEFERSCHEIN')])?.id).toBe(3);
        expect(hauptBeleg([dok(2, 'AUFTRAGSBESTAETIGUNG', null)])).toBeUndefined();
    });
});

describe('aufklappText', () => {
    it('Belege und Artikel; dieselben Artikel auf AB und Lieferschein zählen einmal', () => {
        expect(aufklappText([dok(1, 'AUFTRAGSBESTAETIGUNG'), dok(2, 'LIEFERSCHEIN')])).toBe('2 Belege, 4 Artikel');
        expect(aufklappText([dok(1, 'AUFTRAGSBESTAETIGUNG', 1)])).toBe('1 Beleg, 1 Artikel');
        expect(aufklappText([dok(1, 'LIEFERSCHEIN', 0)])).toBe('1 Beleg');
    });
    it('zählt Teillieferungen zusammen; eine Teilrechnung macht die Bestellung nicht kleiner', () => {
        expect(aufklappText([dok(1, 'LIEFERSCHEIN', 2), dok(2, 'LIEFERSCHEIN', 3)])).toBe('2 Belege, 5 Artikel');
        expect(aufklappText([dok(1, 'AUFTRAGSBESTAETIGUNG', 9), dok(2, 'RECHNUNG', 2)])).toBe('2 Belege, 9 Artikel');
    });
    it('alte Versionen zählen als Beleg, ihre Artikel aber nicht doppelt; Angebote sind Alternativen', () => {
        const fassung = (id: number, anzahl: number) => beleg(id, 'AUFTRAGSBESTAETIGUNG', 'AB-1', `2026-09-0${id}`, { positionenAnzahl: anzahl });
        expect(aufklappText([ersetztDurch(fassung(1, 6), 2), fassung(2, 5)])).toBe('2 Belege, 5 Artikel');
        expect(aufklappText([dok(1, 'ANGEBOT', 9), dok(2, 'ANGEBOT', 6, '2026-09-25')])).toBe('2 Belege, 6 Artikel');
    });
    it('nur eine Gutschrift: ihre Artikel zählen, neben einer Rechnung nicht', () => {
        expect(aufklappText([dok(1, 'GUTSCHRIFT', 2)])).toBe('1 Beleg, 2 Artikel');
        expect(aufklappText([dok(1, 'RECHNUNG', 1), dok(2, 'GUTSCHRIFT', 2)])).toBe('2 Belege, 1 Artikel');
    });
    it('ohne bekannte Artikelzahl', () => {
        expect(aufklappText([dok(1, 'AUFTRAGSBESTAETIGUNG', null)])).toBe('Mehr anzeigen');
    });
});
