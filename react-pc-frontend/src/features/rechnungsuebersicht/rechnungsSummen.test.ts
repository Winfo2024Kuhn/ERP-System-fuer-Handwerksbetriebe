import { describe, expect, it } from 'vitest';
import { ausgangKennzahlen, eingangKennzahlen } from './rechnungsSummen';
import type { AusgangsrechnungDto, EingangsrechnungDto } from './rechnungsuebersichtTypen';

const ausgang = (werte: Partial<AusgangsrechnungDto>): AusgangsrechnungDto => ({
    id: 1, dokumentid: 'RE-1', geschaeftsdokumentart: 'Rechnung', rechnungsdatum: '2025-03-10', faelligkeitsdatum: null,
    nettoBetrag: 0, bruttoBetrag: 0, bezahlt: false, originalDateiname: 'RE-1.pdf', pdfUrl: null,
    projektId: null, projektAuftragsnummer: null, projektKunde: 'Max Mustermann', ...werte,
});

const eingang = (werte: Partial<EingangsrechnungDto>): EingangsrechnungDto => ({
    id: 1, dokumentId: 1, lieferantId: 1, lieferantName: 'Musterlieferant GmbH', dokumentNummer: 'ER-1', dokumentDatum: '2025-03-10',
    betragNetto: 0, betragBrutto: 0, bezahlt: false, zahlungsart: null, originalDateiname: null, pdfUrl: null, ...werte,
});

describe('ausgangKennzahlen', () => {
    it('summiert netto und brutto, Gutschrift und Storno ziehen mit ihrem negativen Vorzeichen ab', () => {
        const k = ausgangKennzahlen([
            ausgang({ id: 1, nettoBetrag: 1_000, bruttoBetrag: 1_190, bezahlt: true }),
            ausgang({ id: 2, nettoBetrag: 500, bruttoBetrag: 595, storniert: true }),
            ausgang({ id: 3, nettoBetrag: -500, bruttoBetrag: -595, storno: true }),
            ausgang({ id: 4, geschaeftsdokumentart: 'Gutschrift', nettoBetrag: -100, bruttoBetrag: -119, bezahlt: false }),
        ]);

        expect(k.summe.netto).toBeCloseTo(900);
        expect(k.summe.brutto).toBeCloseTo(1_071);
        expect(k.anzahl).toBe(4);
        expect(k.bezahlt).toBe(1);
    });

    it('zählt als offen nur nicht bezahlte, nicht stornierte Rechnungen, mit Nettosumme', () => {
        const k = ausgangKennzahlen([
            ausgang({ id: 1, nettoBetrag: 1_000, bruttoBetrag: 1_190, bezahlt: false }),
            ausgang({ id: 2, nettoBetrag: 200, bruttoBetrag: 238, bezahlt: false }),
            ausgang({ id: 3, nettoBetrag: 500, bruttoBetrag: 595, bezahlt: false, storniert: true }),
            ausgang({ id: 4, nettoBetrag: -500, bruttoBetrag: -595, bezahlt: false, storno: true }),
            ausgang({ id: 5, nettoBetrag: 300, bruttoBetrag: 357, bezahlt: null }),
            ausgang({ id: 6, nettoBetrag: 50, bruttoBetrag: 59.5, bezahlt: true }),
        ]);

        expect(k.offen).toBe(2);
        expect(k.offenNetto).toBeCloseTo(1_200);
    });

    it('lässt Rechnungen ohne Nettobetrag aus der Nettosumme weg und zählt sie', () => {
        const k = ausgangKennzahlen([
            ausgang({ id: 1, nettoBetrag: 1_000, bruttoBetrag: 1_190 }),
            ausgang({ id: 2, nettoBetrag: null, bruttoBetrag: 119 }),
            ausgang({ id: 3, nettoBetrag: undefined, bruttoBetrag: null }),
        ]);

        expect(k.summe.netto).toBeCloseTo(1_000);
        expect(k.summe.brutto).toBeCloseTo(1_309);
        expect(k.ohneNetto).toBe(1);
    });

    it('liefert für eine leere Liste lauter Nullen', () => {
        expect(ausgangKennzahlen([])).toEqual({
            summe: { netto: 0, brutto: 0 }, anzahl: 0, bezahlt: 0, offen: 0, offenNetto: 0, ohneNetto: 0,
        });
    });
});

describe('eingangKennzahlen', () => {
    it('summiert netto und brutto, eine Lieferanten-Gutschrift bleibt negativ', () => {
        const k = eingangKennzahlen([
            eingang({ id: 1, betragNetto: 200, betragBrutto: 238, bezahlt: true }),
            eingang({ id: 2, betragNetto: -100, betragBrutto: -119, bezahlt: false }),
            eingang({ id: 3, betragNetto: 50, betragBrutto: 59.5, bezahlt: false }),
        ]);

        expect(k.summe.netto).toBeCloseTo(150);
        expect(k.summe.brutto).toBeCloseTo(178.5);
        expect(k.anzahl).toBe(3);
        expect(k.bezahlt).toBe(1);
        expect(k.offen).toBe(2);
        expect(k.offenNetto).toBeCloseTo(-50);
    });

    it('zählt fehlende Nettobeträge', () => {
        const k = eingangKennzahlen([eingang({ betragNetto: null, betragBrutto: 119 })]);

        expect(k.summe.netto).toBe(0);
        expect(k.summe.brutto).toBeCloseTo(119);
        expect(k.ohneNetto).toBe(1);
    });
});
