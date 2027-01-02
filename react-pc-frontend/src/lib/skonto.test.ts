import { describe, expect, it } from 'vitest';
import {
    SKONTO_AUSGESCHALTET, betragMitSkonto, entwurfAus, istSkontoDokument, pruefeSkonto, skontoBetrag, skontoFrist, skontoFuerKunden, skontoText, werteAus,
} from './skonto';

describe('pruefeSkonto', () => {
    it('nimmt gültige Werte mit Komma an', () => {
        expect(pruefeSkonto({ prozent: '2,5', tage: '10' })).toEqual({ gueltig: true, werte: { prozent: 2.5, tage: 10 } });
        expect(pruefeSkonto({ prozent: ' 20 ', tage: '365' })).toEqual({ gueltig: true, werte: { prozent: 20, tage: 365 } });
    });

    it.each(['', '0', '20,01', '2,555', 'zwei', '-2'])('lehnt Prozent „%s“ ab', prozent => {
        const ergebnis = pruefeSkonto({ prozent, tage: '10' });
        expect(ergebnis.gueltig).toBe(false);
        if (!ergebnis.gueltig) {
            expect(ergebnis.prozentFehler).toBe('Trag einen Prozentsatz über 0 bis 20 ein, z. B. 2 oder 2,5.');
            expect(ergebnis.tageFehler).toBeUndefined();
        }
    });

    it.each(['', '0', '366', '1,5', 'zehn'])('lehnt Tage „%s“ ab', tage => {
        const ergebnis = pruefeSkonto({ prozent: '2', tage });
        expect(ergebnis.gueltig).toBe(false);
        if (!ergebnis.gueltig) expect(ergebnis.tageFehler).toBe('Trag ganze Tage von 1 bis 365 ein.');
    });
});

describe('Rechnen wie der Server', () => {
    it('rundet den Skontobetrag kaufmännisch auf Cent', () => {
        expect(skontoBetrag(1190, 2)).toBe(23.8);
        expect(betragMitSkonto(1190, 2)).toBe(1166.2);
        expect(skontoBetrag(100.25, 2)).toBe(2.01); // 2,005 wird aufgerundet
    });

    it('zählt den letzten Tag der Frist mit, auch über den Jahreswechsel', () => {
        expect(skontoFrist('2026-12-28', 10)).toBe('2027-01-07');
        expect(skontoFrist('', 10)).toBeNull();
    });
});

describe('Anzeige und Entwurf', () => {
    it('nennt das Skonto in Worten', () => {
        expect(skontoText({ prozent: 2, tage: 10 })).toBe('2\u00a0% in 10\u00a0Tagen');
        expect(skontoText({ prozent: 2.5, tage: 1 })).toBe('2,5\u00a0% in 1\u00a0Tag');
        expect(skontoText(null)).toBe('kein Skonto');
    });

    it('wandelt Serverwerte in Werte und Entwurf', () => {
        expect(werteAus(2, 10)).toEqual({ prozent: 2, tage: 10 });
        expect(werteAus(null, null)).toBeNull();
        expect(entwurfAus({ prozent: 2.5, tage: 10 })).toEqual({ prozent: '2,5', tage: '10' });
        expect(entwurfAus(null)).toEqual({ prozent: '', tage: '' });
    });
});

describe('skontoFuerKunden', () => {
    const vorgabe = { modus: 'JE_KUNDE' as const, prozent: 2, tage: 10 };
    const eigenes = { skontoRegel: 'EIGENES' as const, skontoProzent: 3, skontoTage: 7 };

    it('je Kunde zählt die Regel am Kunden', () => {
        expect(skontoFuerKunden(vorgabe, { skontoRegel: 'STANDARD' })).toEqual({ prozent: 2, tage: 10 });
        expect(skontoFuerKunden(vorgabe, {})).toEqual({ prozent: 2, tage: 10 });
        expect(skontoFuerKunden(vorgabe, eigenes)).toEqual({ prozent: 3, tage: 7 });
        expect(skontoFuerKunden(vorgabe, { skontoRegel: 'KEIN' })).toBeNull();
    });

    it('für alle gleich und ausgeschaltet zählen die Werte am Kunden nicht', () => {
        expect(skontoFuerKunden({ ...vorgabe, modus: 'FUER_ALLE' }, eigenes)).toEqual({ prozent: 2, tage: 10 });
        expect(skontoFuerKunden({ ...vorgabe, modus: 'AUS' }, eigenes)).toBeNull();
    });
});

it('Skonto gibt es ab dem Angebot, nie auf Gutschrift, Storno und Mahnung', () => {
    expect(['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG', 'ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG'].every(istSkontoDokument)).toBe(true);
    expect(['GUTSCHRIFT', 'STORNO', 'ERSTE_MAHNUNG'].some(istSkontoDokument)).toBe(false);
    expect(SKONTO_AUSGESCHALTET).toBe('Skonto ist in den Einstellungen ausgeschaltet.');
});
