import { describe, expect, it } from 'vitest';
import { formatIban, ibanLand, normalisiereIban, pruefeBic, pruefeIban, IBAN_FEHLT } from './iban';

// Offizielle Beispiel-IBANs (keine echten Konten).
const DE_GUELTIG = 'DE02120300000000202051';
const AT_GUELTIG = 'AT611904300234573201';

describe('normalisiereIban', () => {
    it('entfernt Leerzeichen und Zeichen außer Buchstaben und Ziffern und schreibt groß', () => {
        expect(normalisiereIban(' de02 1203-0000 0000 2020 51 ')).toBe(DE_GUELTIG);
    });
    it('kappt bei 34 Zeichen', () => {
        expect(normalisiereIban('D'.repeat(40))).toHaveLength(34);
    });
});

describe('formatIban', () => {
    it('setzt Vierergruppen', () => {
        expect(formatIban(DE_GUELTIG)).toBe('DE02 1203 0000 0000 2020 51');
        expect(formatIban('de02 12')).toBe('DE02 12');
        expect(formatIban('')).toBe('');
    });
});

describe('ibanLand', () => {
    it('kennt Länder mit fester Länge', () => {
        expect(ibanLand('DE')).toEqual({ name: 'Deutschland', laenge: 22 });
        expect(ibanLand('XX')).toBeNull();
    });
});

describe('pruefeIban', () => {
    it('nimmt gültige IBANs an, auch mit Leerzeichen und klein', () => {
        expect(pruefeIban(DE_GUELTIG)).toBeNull();
        expect(pruefeIban('de02 1203 0000 0000 2020 51')).toBeNull();
        expect(pruefeIban(AT_GUELTIG)).toBeNull();
    });
    it('meldet eine leere IBAN', () => {
        expect(pruefeIban('  ')).toBe(IBAN_FEHLT);
    });
    it('meldet ein fehlendes Länderkürzel', () => {
        expect(pruefeIban('1202120300000000202051')).toMatch(/Länderkürzel/);
    });
    it('meldet die falsche Länge mit Land und Zahl', () => {
        expect(pruefeIban('DE0212030000000020205')).toBe('Eine IBAN aus Deutschland hat 22 Zeichen, hier sind es 21.');
    });
    it('meldet eine falsche Prüfziffer', () => {
        expect(pruefeIban('DE03120300000000202051')).toMatch(/Prüfziffer/);
    });
    it('prüft unbekannte Länder nur nach Format und Prüfziffer', () => {
        // Gültige Prüfziffer, Land ohne Längentabelle
        expect(pruefeIban('XX12345678901')).toMatch(/Prüfziffer|ungültig/);
        expect(pruefeIban('DE02')).toMatch(/22 Zeichen/);
    });
    it('lehnt Sonderzeichen und Skript-Text ab, ohne sie zu übernehmen', () => {
        expect(pruefeIban('<script>alert(1)</script>')).not.toBeNull();
    });
});

describe('pruefeBic', () => {
    it('lässt einen leeren BIC zu', () => {
        expect(pruefeBic('')).toBeNull();
    });
    it('nimmt 8 und 11 Zeichen an', () => {
        expect(pruefeBic('BYLADEM1')).toBeNull();
        expect(pruefeBic('byladem1001')).toBeNull();
    });
    it('lehnt andere Längen ab', () => {
        expect(pruefeBic('BYLADEM10')).toBe('Der BIC ist ungültig (8 oder 11 Zeichen).');
    });
});
