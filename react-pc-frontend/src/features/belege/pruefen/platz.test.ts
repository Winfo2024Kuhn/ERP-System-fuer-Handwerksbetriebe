import { describe, expect, it } from 'vitest';
import { PLATZ_TEXT, belegartVon, folgeSatz, istKassenbon, platzVon } from './platz';

describe('belegartVon', () => {
    it.each([
        ['BELEG', 7, 'BELEG'], ['BELEG', null, 'BELEG'], [null, null, 'BELEG'], ['SONSTIG', null, 'BELEG'],
        [null, 7, 'RECHNUNG'], ['SONSTIG', 7, 'RECHNUNG'], ['RECHNUNG', null, 'RECHNUNG'], ['LIEFERSCHEIN', 7, 'LIEFERSCHEIN'],
        ['WERKSTOFFZEUGNIS', 7, 'WERKSTOFFZEUGNIS'], ['UNBEKANNT', null, 'BELEG'], ['BELEG', 0, 'BELEG'], [null, 0, 'BELEG'],
    ])('%s mit Lieferant %s ist %s', (typ, lieferant, art) => {
        expect(belegartVon(typ, lieferant)).toBe(art);
        expect(istKassenbon(typ, lieferant)).toBe(art === 'BELEG');
    });
});

describe('platzVon nach der Tabelle im Vertrag', () => {
    it.each([
        [{ art: 'BELEG', bar: true, bezahlt: true, mitLieferant: false }, 'KASSE'],
        [{ art: 'BELEG', bar: true, bezahlt: true, mitLieferant: true }, 'KASSE'],
        [{ art: 'RECHNUNG', bar: true, bezahlt: true, mitLieferant: true }, 'KASSE_UND_RECHNUNGEN'],
        [{ art: 'RECHNUNG', bar: true, bezahlt: true, mitLieferant: false }, 'KASSE'],
        [{ art: 'LIEFERSCHEIN', bar: true, bezahlt: true, mitLieferant: true }, 'KASSE'],
        [{ art: 'GUTSCHRIFT', bar: false, bezahlt: true, mitLieferant: true }, 'RECHNUNGEN'],
        [{ art: 'RECHNUNG', bar: false, bezahlt: false, mitLieferant: true }, 'RECHNUNGEN_UND_OFFENE_POSTEN'],
        [{ art: 'BELEG', bar: false, bezahlt: true, mitLieferant: true }, 'KASSENBONS'],
        [{ art: 'RECHNUNG', bar: false, bezahlt: true, mitLieferant: false }, 'KASSENBONS'],
        [{ art: 'LIEFERSCHEIN', bar: false, bezahlt: false, mitLieferant: true }, 'BESTELLUNGEN'],
        [{ art: 'ANGEBOT', bar: false, bezahlt: false, mitLieferant: false }, 'KASSENBONS'],
    ] as const)('%o steht in %s', (stand, platz) => {
        expect(platzVon(stand)).toBe(platz);
    });

    it('nennt jeden Platz so, wie er im Menü heißt', () => {
        expect(PLATZ_TEXT.RECHNUNGEN_UND_OFFENE_POSTEN).toBe('Rechnungen und Offene Posten');
        expect(PLATZ_TEXT.KASSENBONS).toBe('Belege, Kassenbons');
    });
});

describe('folgeSatz', () => {
    it('nennt bei Bargeld den Platz und was danach in der Kasse ist', () => {
        expect(folgeSatz({ platz: 'KASSE', bar: true, verlaesstKasse: false, bargeldDanach: 362.1 }))
            .toBe('Steht danach in Kasse. Bargeld danach: 362,10\u00a0€.');
    });
    it('ohne bekannten Kassenstand bleibt es beim Platz', () => {
        expect(folgeSatz({ platz: 'KASSE_UND_RECHNUNGEN', bar: true, verlaesstKasse: false, bargeldDanach: null }))
            .toBe('Steht danach in Kasse und Rechnungen.');
    });
    it('sagt ohne Bargeld, dass in die Kasse nichts kommt', () => {
        expect(folgeSatz({ platz: 'KASSENBONS', bar: false, verlaesstKasse: false, bargeldDanach: null }))
            .toBe('Steht danach in Belege, Kassenbons. In die Kasse kommt nichts.');
    });
    it('eine offene Rechnung steht nur mit ihrem Platz da', () => {
        expect(folgeSatz({ platz: 'RECHNUNGEN_UND_OFFENE_POSTEN', bar: false, verlaesstKasse: false, bargeldDanach: null }))
            .toBe('Steht danach in Rechnungen und Offene Posten.');
    });
    it('Wechsel von bar auf nicht bar wartet noch einmal auf die Prüfung', () => {
        expect(folgeSatz({ platz: 'RECHNUNGEN_UND_OFFENE_POSTEN', bar: false, verlaesstKasse: false, bargeldDanach: null, unklar: true }))
            .toBe('Steht danach in Rechnungen. Ist sie noch nicht bezahlt, auch in Offene Posten.');
        expect(folgeSatz({ platz: 'KASSENBONS', bar: false, verlaesstKasse: true, bargeldDanach: null }))
            .toBe('Kommt nicht in die Kasse. Wartet danach unter Belege, Noch zu prüfen.');
    });
});
