import { describe, expect, it } from 'vitest';
import { ersteSeite, pruefeSeiten, seitenAlsText, seitenNummern, SEITEN_FORMAT_MELDUNG } from './pdfSeiten';

describe('pruefeSeiten', () => {
    it('lässt ein leeres Feld zu: dann gilt die ganze PDF', () => {
        expect(pruefeSeiten('', 12)).toEqual({ ok: true, wert: '' });
        expect(pruefeSeiten('   ', null)).toEqual({ ok: true, wert: '' });
    });

    it.each(['1', '1-2', '1,3', '1,3-4', ' 3 - 4 , 7 ', '12'])('nimmt „%s“ an', eingabe => {
        expect(pruefeSeiten(eingabe, 12)).toEqual({ ok: true, wert: eingabe.trim() });
    });

    it.each(['a', '1-', '-2', '1,,2', '1;2', '1-2-3', '0', '4-3', '1.5', `1,${'2,'.repeat(25)}3`])('lehnt „%s“ mit der Format-Meldung ab', eingabe => {
        expect(pruefeSeiten(eingabe, 99)).toEqual({ ok: false, meldung: SEITEN_FORMAT_MELDUNG });
    });

    it('nennt die Seite, die es in der PDF nicht gibt', () => {
        // Wie der Server: bei einem Bereich die größte Nummer.
        expect(pruefeSeiten('3-14', 12)).toEqual({ ok: false, meldung: 'Seite 14 gibt es in der PDF nicht. Sie hat 12 Seiten.' });
        expect(pruefeSeiten('1,20-25', 12)).toEqual({ ok: false, meldung: 'Seite 25 gibt es in der PDF nicht. Sie hat 12 Seiten.' });
        expect(pruefeSeiten('2', 1)).toEqual({ ok: false, meldung: 'Seite 2 gibt es in der PDF nicht. Sie hat 1 Seite.' });
    });

    it('prüft ohne bekannte Seitenzahl nur das Format', () => {
        expect(pruefeSeiten('40', null)).toEqual({ ok: true, wert: '40' });
    });

    it('nutzt die Meldung aus dem Vertrag', () => {
        expect(SEITEN_FORMAT_MELDUNG).toBe('Bitte die Seiten so angeben: 1 oder 1-2 oder 1,3.');
    });
});

describe('ersteSeite', () => {
    it('liefert die kleinste Seite', () => {
        expect(ersteSeite('7, 3-4')).toBe(3);
        expect(ersteSeite('5')).toBe(5);
    });
    it('liefert null bei leerem oder ungültigem Text', () => {
        expect(ersteSeite('')).toBeNull();
        expect(ersteSeite(null)).toBeNull();
        expect(ersteSeite('x')).toBeNull();
    });
});

describe('seitenNummern', () => {
    it('zählt alle genannten Seiten einzeln auf', () => {
        expect(seitenNummern('1,3-5')).toEqual([1, 3, 4, 5]);
        expect(seitenNummern('x')).toBeNull();
    });
});

describe('seitenAlsText', () => {
    it('fasst aufeinanderfolgende Seiten zusammen, wie der Server', () => {
        expect(seitenAlsText([1, 2, 4])).toBe('1-2,4');
        expect(seitenAlsText([4, 2, 1, 2])).toBe('1-2,4');
        expect(seitenAlsText([3])).toBe('3');
        expect(seitenAlsText([])).toBe('');
    });
});
