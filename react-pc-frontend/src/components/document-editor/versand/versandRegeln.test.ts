import { describe, it, expect } from 'vitest';
import type { AusgangsGeschaeftsDokumentTyp } from '../../../types';
import { eRechnungMoeglich, exportDateiname, faelligkeitIso, legtPdfBeimMailenAb, mailPdfDateiname, pruefeFormat } from './versandRegeln';

describe('eRechnungMoeglich', () => {
    it.each<AusgangsGeschaeftsDokumentTyp>(['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG', 'GUTSCHRIFT', 'STORNO'])(
        '%s: ja, aber nie als Entwurf', typ => {
            expect(eRechnungMoeglich(typ, false)).toBe(true);
            expect(eRechnungMoeglich(typ, true)).toBe(false);
        });

    it.each<AusgangsGeschaeftsDokumentTyp>(['ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'ZAHLUNGSERINNERUNG'])('%s: nein', typ => {
        expect(eRechnungMoeglich(typ, false)).toBe(false);
    });
});

describe('pruefeFormat', () => {
    it('lässt das normale PDF immer durch, die E-Rechnung nur bei Rechnungen', () => {
        expect(() => pruefeFormat('pdf', 'ANGEBOT', true)).not.toThrow();
        expect(() => pruefeFormat('zugferd', 'RECHNUNG', false)).not.toThrow();
        expect(() => pruefeFormat('zugferd', 'ANGEBOT', false)).toThrow('Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und Stornos.');
        expect(() => pruefeFormat('zugferd', 'RECHNUNG', true)).toThrow('Aus einem Entwurf lässt sich keine E-Rechnung erstellen.');
    });
});

describe('faelligkeitIso', () => {
    it('zählt das Zahlungsziel in lokaler Zeit dazu, auch über den Jahreswechsel', () => {
        expect(faelligkeitIso('2026-11-03', 14)).toBe('2026-11-17');
        expect(faelligkeitIso('2026-12-20', 14)).toBe('2027-01-03');
    });

    it('fällt ohne gültiges Datum auf den Ausgangswert zurück', () => {
        expect(faelligkeitIso('kaputt', 14)).toBe('kaputt');
    });
});

describe('Dateinamen', () => {
    it('benennt den Download nach Typ und Nummer', () => {
        expect(exportDateiname('RECHNUNG', 'RE-1', 'pdf')).toBe('rechnung_RE-1.pdf');
        expect(exportDateiname('RECHNUNG', '', 'zugferd')).toBe('zugferd_rechnung_neu.pdf');
    });

    it('benennt den Mail-Anhang lesbar, Entwürfe mit Vorsilbe', () => {
        expect(mailPdfDateiname({ typLabel: 'Angebot', nummer: 'AG-1', format: 'pdf', entwurf: false })).toBe('Angebot_AG-1.pdf');
        expect(mailPdfDateiname({ typLabel: 'Rechnung', nummer: 'RE-1', format: 'zugferd', entwurf: false })).toBe('ZUGFeRD_Rechnung_RE-1.pdf');
        expect(mailPdfDateiname({ typLabel: 'Rechnung', nummer: '', format: 'pdf', entwurf: true })).toBe('ENTWURF_Rechnung_Entwurf.pdf');
    });
});

describe('legtPdfBeimMailenAb', () => {
    const basis = { entwurf: false, buchtBeimSenden: false, istRechnung: false };

    it('legt Angebote, Nachtragsangebote und Auftragsbestätigungen ab (Freigabe-Link)', () => {
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'ANGEBOT' })).toBe(true);
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'NACHTRAGSANGEBOT' })).toBe(true);
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'AUFTRAGSBESTAETIGUNG' })).toBe(true);
    });

    it('legt gebuchte Rechnungen ab, ungebuchte erst nach dem Buchen', () => {
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'RECHNUNG', istRechnung: true })).toBe(true);
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'RECHNUNG', istRechnung: true, buchtBeimSenden: true })).toBe(false);
    });

    it('legt Entwürfe und sonstige Typen nicht ab', () => {
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'ANGEBOT', entwurf: true })).toBe(false);
        expect(legtPdfBeimMailenAb({ ...basis, dokumentTyp: 'ZAHLUNGSERINNERUNG' })).toBe(false);
    });
});
