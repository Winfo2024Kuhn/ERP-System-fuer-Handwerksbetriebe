import { describe, expect, it } from 'vitest';
import { betragEntwurf, BETRAG_FEHLT, mehrAlsRechnung, pruefeGezahlt, skontoWahl, vorbelegung, zeigeGezahlt } from './gezahltBetrag';

const rechnung = {
    betragBrutto: 1190,
    skontoProzent: 2,
    skontoFrist: '2026-12-28',
    skontoAbgelaufen: false,
    vorschlagGezahltBrutto: 1166.2,
    betragMitSkonto: 1166.21,
    tatsaechlichGezahlt: null,
    bezahlt: false,
};

describe('pruefeGezahlt', () => {
    it('liest deutsche Beträge, auch mit Tausenderpunkt', () => {
        expect(pruefeGezahlt('1166,20')).toEqual({ wert: 1166.2 });
        expect(pruefeGezahlt('1.166,2')).toEqual({ wert: 1166.2 });
        expect(pruefeGezahlt(' 50 ')).toEqual({ wert: 50 });
    });
    it('lehnt leer und 0 mit derselben Meldung wie der Server ab', () => {
        expect(pruefeGezahlt('')).toEqual({ fehler: BETRAG_FEHLT });
        expect(pruefeGezahlt('0,00')).toEqual({ fehler: BETRAG_FEHLT });
        expect(BETRAG_FEHLT).toBe('Bitte gib einen Betrag über 0 € ein.');
    });
    it('lehnt Unlesbares, Minus, drei Nachkommastellen und Riesenbeträge ab', () => {
        expect(pruefeGezahlt('abc')).toHaveProperty('fehler');
        expect(pruefeGezahlt('-5')).toEqual({ fehler: BETRAG_FEHLT });
        expect(pruefeGezahlt('1,234')).toEqual({ fehler: 'Bitte höchstens zwei Stellen nach dem Komma eingeben.' });
        expect(pruefeGezahlt('100000000')).toEqual({ fehler: 'Der Betrag ist zu groß.' });
    });
});

describe('skontoWahl', () => {
    it('nimmt den Skonto-Betrag des Servers, ohne selbst zu runden', () => {
        expect(skontoWahl(rechnung)).toEqual({ brutto: 1190, mitSkonto: 1166.21, prozent: 2, frist: '2026-12-28', fristAbgelaufen: false });
    });
    it('nimmt ihn auch nach Ablauf der Frist, wenn der Vorschlag der volle Betrag ist', () => {
        expect(skontoWahl({ ...rechnung, vorschlagGezahltBrutto: 1190, skontoAbgelaufen: true })?.mitSkonto).toBe(1166.21);
    });
    it('gibt nichts ohne Skonto-Betrag vom Server, ohne Skonto oder ohne Betrag', () => {
        expect(skontoWahl({ ...rechnung, betragMitSkonto: null })).toBeNull();
        expect(skontoWahl({ ...rechnung, skontoProzent: null })).toBeNull();
        expect(skontoWahl({ ...rechnung, skontoProzent: 0 })).toBeNull();
        expect(skontoWahl({ ...rechnung, betragBrutto: null })).toBeNull();
    });
});

describe('vorbelegung', () => {
    it('nimmt beim Bezahlen den Vorschlag des Servers, sonst den Rechnungsbetrag', () => {
        expect(vorbelegung(rechnung, 'bezahlt')).toBe('1166,20');
        expect(vorbelegung({ ...rechnung, vorschlagGezahltBrutto: null }, 'bezahlt')).toBe('1190,00');
        expect(vorbelegung({ ...rechnung, vorschlagGezahltBrutto: null, betragBrutto: null }, 'bezahlt')).toBe('');
    });
    it('nimmt beim Ändern den gespeicherten Betrag', () => {
        expect(vorbelegung({ ...rechnung, bezahlt: true, tatsaechlichGezahlt: 1100 }, 'aendern')).toBe('1100,00');
    });
});

describe('betragEntwurf', () => {
    it('schreibt zwei Nachkommastellen mit Komma, ohne Tausenderpunkt', () => {
        expect(betragEntwurf(1166.2)).toBe('1166,20');
    });
});

describe('zeigeGezahlt', () => {
    it('zeigt den gezahlten Betrag nur, wenn er vom Rechnungsbetrag abweicht', () => {
        expect(zeigeGezahlt({ ...rechnung, bezahlt: true, tatsaechlichGezahlt: 1166.2 })).toBe(true);
        expect(zeigeGezahlt({ ...rechnung, bezahlt: true, tatsaechlichGezahlt: 1190 })).toBe(false);
        expect(zeigeGezahlt({ ...rechnung, bezahlt: false, tatsaechlichGezahlt: 1166.2 })).toBe(false);
        expect(zeigeGezahlt({ ...rechnung, bezahlt: true, tatsaechlichGezahlt: 50, betragBrutto: null })).toBe(true);
    });
    it('zeigt bei Gutschriften nie einen gezahlten Betrag', () => {
        expect(zeigeGezahlt({ ...rechnung, typ: 'GUTSCHRIFT', bezahlt: true, tatsaechlichGezahlt: -50, betragBrutto: -119 })).toBe(false);
    });
});

describe('mehrAlsRechnung', () => {
    it('meldet nur echte Mehrbeträge', () => {
        expect(mehrAlsRechnung(1200, 1190)).toBe(true);
        expect(mehrAlsRechnung(1190, 1190)).toBe(false);
        expect(mehrAlsRechnung(1200, null)).toBe(false);
    });
});
