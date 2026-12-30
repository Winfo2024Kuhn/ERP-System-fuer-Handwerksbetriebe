import { describe, expect, it } from 'vitest';
import { bestellwert, fassungen, rechnungZuGutschrift } from './geltendeBelege';
import { beleg, VIELE_BELEGE } from './ketteBeispiele.testdaten';
import type { KetteDokument } from './ketteTypen';

const ab = (id: number, nummer: string | null, datum: string, extra: Partial<KetteDokument> = {}) => beleg(id, 'AUFTRAGSBESTAETIGUNG', nummer, datum, extra);
const re = (id: number, betragBrutto: number | null) => beleg(id, 'RECHNUNG', `RE-${id}`, '2026-10-01', { betragBrutto });
const gs = (id: number, betragBrutto: number | null) => beleg(id, 'GUTSCHRIFT', `GS-${id}`, '2026-10-02', { betragBrutto });
const an = (id: number, betragBrutto: number | null, datum = '2026-08-01') => beleg(id, 'ANGEBOT', `AN-${id}`, datum, { betragBrutto });
const ids = (belege: KetteDokument[]) => belege.map(b => b.id);
/** Je geltendem Beleg: [Id, Ids seiner alten Versionen]. */
const stand = (belege: KetteDokument[], typ: KetteDokument['typ'] = 'AUFTRAGSBESTAETIGUNG') => fassungen(belege, typ).geltend.map(f => [f.beleg.id, ids(f.alteVersionen)]);
const wert = (...belege: KetteDokument[]) => { const w = bestellwert(belege); return w && [w.betrag, w.herkunft, w.fehlend]; };

describe('fassungen', () => {
    it('gleiche Nummer ist eine neue Fassung, Schreibweise und Leerzeichen egal; verschiedene Nummern gelten beide', () => {
        const belege = [ab(1, 'AB 77', '2026-09-01'), ab(4, 'Ab 7 7', '2026-09-03'), ab(2, 'ab77 ', '2026-09-05'), ab(3, 'AB78', '2026-09-02')];
        expect(stand(belege)).toEqual([[2, [4, 1]], [3, []]]);
    });
    it('ohne Nummer wird nichts zusammengeworfen; am selben Tag gewinnt die höhere Id', () => {
        expect(stand([ab(1, null, '2026-09-01'), ab(2, null, '2026-09-01'), ab(3, ' ', '2026-09-01')])).toEqual([[3, []], [2, []], [1, []]]);
        expect(stand([ab(1, 'X', '2026-09-01'), ab(2, 'X', '2026-09-01')])).toEqual([[2, [1]]]);
    });
    it('abgelegte zählen erst, wenn alle abgelegt sind', () => {
        const weg = ab(2, 'AB-2', '2026-09-05', { ausgeblendet: true });
        const beide = fassungen([ab(1, 'AB-1', '2026-09-01'), weg], 'AUFTRAGSBESTAETIGUNG');
        expect(ids(beide.geltend.map(f => f.beleg))).toEqual([1]);
        expect(beide.abgelegt.map(f => f.beleg.id)).toEqual([2]);
        expect(stand([weg])).toEqual([[2, []]]);
        expect(fassungen([weg], 'AUFTRAGSBESTAETIGUNG').abgelegt).toEqual([]);
    });
    it('erst nach Nummer, dann nach Ablage: Die abgelegte alte Fassung gehört zur neuen offenen', () => {
        const alt = ab(1, 'AB 7', '2026-09-01', { ausgeblendet: true });
        const { geltend, abgelegt } = fassungen([alt, ab(2, 'AB 7', '2026-09-08')], 'AUFTRAGSBESTAETIGUNG');
        expect(geltend).toMatchObject([{ beleg: { id: 2 }, alteVersionen: [{ id: 1 }], neuereAbgelegt: [] }]);
        expect(abgelegt).toEqual([]);
    });
    it('umgekehrt: Ist die neue abgelegt und die alte offen, gilt die offene; die neue heißt nicht „alt“', () => {
        const neu = ab(2, 'AB 7', '2026-09-08', { ausgeblendet: true });
        const { geltend, abgelegt } = fassungen([ab(1, 'AB 7', '2026-09-01'), neu], 'AUFTRAGSBESTAETIGUNG');
        expect(geltend).toMatchObject([{ beleg: { id: 1 }, alteVersionen: [], neuereAbgelegt: [{ id: 2 }] }]);
        expect(abgelegt).toEqual([]);
    });
    it('sortiert nach dem Beleg, der gilt, nicht nach einer abgelegten neueren Fassung', () => {
        const angebote = [an(1, 900), beleg(3, 'ANGEBOT', 'AN-1', '2026-08-20', { betragBrutto: 950, ausgeblendet: true }), an(2, 1000, '2026-08-10')];
        expect(stand(angebote, 'ANGEBOT')).toEqual([[2, []], [1, []]]);
        expect(wert(...angebote)).toEqual([1000, 'laut neuestem Angebot', 0]);
    });
    it('Lieferscheine und Rechnungen gelten immer alle, auch mit gleicher Nummer oder abgelegt', () => {
        const zwei = [beleg(1, 'LIEFERSCHEIN', 'LS', '2026-09-01', { ausgeblendet: true }), beleg(2, 'LIEFERSCHEIN', 'LS', '2026-09-02')];
        expect(stand(zwei, 'LIEFERSCHEIN')).toEqual([[2, []], [1, []]]);
    });
});

describe('bestellwert', () => {
    it('Kette mit drei Angeboten, zwei ABs, drei Lieferscheinen, zwei Rechnungen: beide Rechnungen zusammen', () => {
        expect(wert(...VIELE_BELEGE.dokumente)).toEqual([1190, 'laut 2 Rechnungen', 0]);
        expect(wert(...VIELE_BELEGE.dokumente.filter(d => d.typ !== 'RECHNUNG'))).toEqual([1190, 'laut AB', 0]);
    });
    it('Gutschrift mindert, egal mit welchem Vorzeichen sie gespeichert ist; gerechnet wird in Cent', () => {
        expect(wert(re(1, 1000), re(2, 200.1), gs(3, -100.2))).toEqual([1099.9, 'laut 2 Rechnungen, 1 Gutschrift', 0]);
        expect(wert(re(1, 1000), gs(3, 100), gs(4, -50))).toEqual([850, 'laut 1 Rechnung, 2 Gutschriften', 0]);
        expect(wert(re(1, 0.1), re(2, 0.2))?.[0]).toBe(0.3);
        expect(wert(re(1, 100), gs(2, -100))?.[0]).toBe(0);
    });
    it('fehlt ein Betrag, steht das dabei', () => {
        expect(wert(re(1, 1000), re(2, null))).toEqual([1000, 'laut 2 Rechnungen', 1]);
        expect(wert(re(1, 1000), gs(2, Number.NaN))).toEqual([1000, 'laut 1 Rechnung, 1 Gutschrift', 1]);
        expect(wert(ab(1, 'A', '2026-09-01', { betragBrutto: 50 }), ab(2, 'B', '2026-09-01'))).toEqual([50, 'laut 2 ABs', 1]);
    });
    it('kennt keine Rechnung einen Betrag, zählt die AB', () => {
        expect(wert(re(1, null), ab(2, 'A', '2026-09-01', { betragBrutto: 50 }))).toEqual([50, 'laut AB', 0]);
        expect(wert(re(1, null))).toBeNull();
    });
    it('verschiedene ABs zusammen, von einer geänderten nur die neue Fassung', () => {
        expect(wert(ab(1, 'A', '2026-09-01', { betragBrutto: 100 }), ab(2, 'B', '2026-09-02', { betragBrutto: 50 }))).toEqual([150, 'laut 2 ABs', 0]);
        expect(wert(ab(1, 'A', '2026-09-01', { betragBrutto: 100 }), ab(2, 'A', '2026-09-02', { betragBrutto: 80 }))).toEqual([80, 'laut AB', 0]);
    });
    it('Gutschrift ohne Rechnung wird nicht von der AB abgezogen', () => {
        expect(wert(ab(1, 'A', '2026-09-01', { betragBrutto: 100 }), gs(2, -20))).toEqual([100, 'laut AB', 0]);
        expect(wert(gs(2, -20))).toBeNull();
    });
    it('Angebote sind Alternativen: das neueste mit Betrag', () => {
        expect(wert(an(1, 100, '2026-08-05'), an(2, 200, '2026-08-01'))).toEqual([100, 'laut neuestem Angebot', 0]);
        // Hat das neueste keinen Betrag, gehört der gezeigte zu einem älteren
        expect(wert(an(1, 100, '2026-08-05'), an(2, 200, '2026-08-01'), an(3, null, '2026-08-09'))).toEqual([100, 'laut älterem Angebot', 1]);
        expect(wert(an(1, 100))).toEqual([100, 'laut Angebot', 0]);
    });
    it('sonst die Lieferscheine; Zeugnis und Sonstiges nennen keinen Bestellwert', () => {
        expect(wert(beleg(1, 'LIEFERSCHEIN', 'L1', null, { betragBrutto: 10 }), beleg(2, 'LIEFERSCHEIN', 'L2', null, { betragBrutto: 20 }))).toEqual([30, 'laut 2 Lieferscheinen', 0]);
        expect(wert(beleg(1, 'SONSTIG', 'S', null, { betragBrutto: 10 }), beleg(2, 'WERKSTOFFZEUGNIS', 'W', null, { betragBrutto: 5 }))).toBeNull();
    });
});

describe('rechnungZuGutschrift', () => {
    it('folgt der Verbindung in beide Richtungen, sonst nichts', () => {
        const belege = [re(1, 100), gs(2, -10), gs(3, -5)];
        expect(rechnungZuGutschrift(belege[1], belege, [{ vonId: 2, zuId: 1 }])?.id).toBe(1);
        expect(rechnungZuGutschrift(belege[1], belege, [{ vonId: 1, zuId: 2 }])?.id).toBe(1);
        expect(rechnungZuGutschrift(belege[2], belege, [{ vonId: 2, zuId: 1 }])).toBeUndefined();
    });
});
