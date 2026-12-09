import { describe, expect, it } from 'vitest';
import {
    EINHEIT_VORSCHLAEGE, KURZFORM_DER_ORDNER_EINHEIT, MAX_EINHEIT_LAENGE, bereinigeEinheit, einheitPruefen, einheitVorschlaege,
    einheitVorschlagText, gleicheEinheit,
} from './einheiten';

describe('EINHEIT_VORSCHLAEGE', () => {
    it('enthält die gängigen Einheiten in fester Reihenfolge', () => {
        expect(EINHEIT_VORSCHLAEGE.map((v) => v.kurz)).toEqual(
            ['m', 'm²', 'm³', 'kg', 't', 'Stk', 'Std', 'Tag', 'km', 'l', 'psch', 'Satz', 'Paar'],
        );
    });

    it('jede Kurzform passt in die Grenze des Servers', () => {
        expect(MAX_EINHEIT_LAENGE).toBe(20);
        expect(EINHEIT_VORSCHLAEGE.every((v) => v.kurz.length <= MAX_EINHEIT_LAENGE)).toBe(true);
    });
});

describe('einheitVorschlagText', () => {
    it('zeigt Kurzform mit Beschreibung, ohne Beschreibung nur die Kurzform', () => {
        expect(einheitVorschlagText({ kurz: 'm', name: 'Laufende Meter' })).toBe('m – Laufende Meter');
        expect(einheitVorschlagText({ kurz: 'Tag' })).toBe('Tag');
    });
});

describe('einheitVorschlaege', () => {
    it('ohne Eingabe alle Vorschläge', () => {
        expect(einheitVorschlaege('')).toHaveLength(EINHEIT_VORSCHLAEGE.length);
        expect(einheitVorschlaege('   ')).toHaveLength(EINHEIT_VORSCHLAEGE.length);
    });

    it('findet über den Anfang der Kurzform, ohne Groß-/Kleinschreibung', () => {
        expect(einheitVorschlaege('st').map((v) => v.kurz)).toEqual(['Stk', 'Std']);
        expect(einheitVorschlaege('PS').map((v) => v.kurz)).toEqual(['psch']);
    });

    it('findet ab zwei Zeichen auch über die Beschreibung, Kurzform-Treffer zuerst', () => {
        expect(einheitVorschlaege('pausch').map((v) => v.kurz)).toEqual(['psch']);
        expect(einheitVorschlaege('kilo').map((v) => v.kurz)).toEqual(['kg', 'km']);
        expect(einheitVorschlaege('ta').map((v) => v.kurz)).toEqual(['Tag']);
    });

    it('ein einzelner Buchstabe sucht nur in der Kurzform', () => {
        expect(einheitVorschlaege('m').map((v) => v.kurz)).toEqual(['m', 'm²', 'm³']);
    });

    it('eigene Einheit ohne Treffer ergibt eine leere Liste', () => {
        expect(einheitVorschlaege('Sack')).toEqual([]);
    });
});

describe('einheitPruefen', () => {
    it('verlangt eine Einheit', () => {
        expect(einheitPruefen('')).toBe('Bitte geben Sie eine Einheit an, z. B. m, Std oder km.');
        expect(einheitPruefen('   ')).toBe('Bitte geben Sie eine Einheit an, z. B. m, Std oder km.');
    });

    it('erlaubt bis 20 Zeichen nach dem Trimmen', () => {
        expect(einheitPruefen('Sack')).toBeNull();
        expect(einheitPruefen(`  ${'x'.repeat(20)}  `)).toBeNull();
        expect(einheitPruefen('x'.repeat(21))).toBe('Die Einheit darf höchstens 20 Zeichen lang sein.');
    });
});

describe('einheitPruefen zählt Zeichen wie der Server', () => {
    it('Emoji und andere Zeichen außerhalb der Grundebene zählen als ein Zeichen', () => {
        expect(einheitPruefen('😀'.repeat(20))).toBeNull();
        expect(einheitPruefen('😀'.repeat(21))).toBe('Die Einheit darf höchstens 20 Zeichen lang sein.');
    });

    it('prüft die bereinigte Einheit', () => {
        expect(einheitPruefen('\u200B\t')).toBe('Bitte geben Sie eine Einheit an, z. B. m, Std oder km.');
    });
});

describe('KURZFORM_DER_ORDNER_EINHEIT', () => {
    it('kennt die Kurzform jeder Ordner-Einheit, passend zu den Vorschlägen', () => {
        expect(KURZFORM_DER_ORDNER_EINHEIT).toEqual({ LAUFENDE_METER: 'm', QUADRATMETER: 'm²', KILOGRAMM: 'kg', STUECK: 'Stk' });
        const vorschlaege = EINHEIT_VORSCHLAEGE.map((v) => v.kurz);
        expect(Object.values(KURZFORM_DER_ORDNER_EINHEIT).every((kurz) => vorschlaege.includes(kurz))).toBe(true);
    });
});

describe('bereinigeEinheit (wie LeistungEinheit.bereinige im Backend)', () => {
    it('trimmt und fasst Leerraum innen zu einem Leerzeichen zusammen', () => {
        expect(bereinigeEinheit('  lfd.\t\n m  ')).toBe('lfd. m');
        expect(bereinigeEinheit('lfd.\u00A0\u00A0m')).toBe('lfd. m');
        expect(bereinigeEinheit('m\u2003²')).toBe('m ²');
    });

    it('entfernt Steuerzeichen und unsichtbare Zeichen', () => {
        expect(bereinigeEinheit('S\u0007td\u200B')).toBe('Std');
        expect(bereinigeEinheit('\uFEFFkm\u00AD')).toBe('km');
        expect(bereinigeEinheit('l \u200B m')).toBe('l m');
    });

    it('macht aus alten Enum-Namen die Kurzform', () => {
        expect(bereinigeEinheit('LAUFENDE_METER')).toBe('m');
        expect(bereinigeEinheit('stueck')).toBe('Stk');
    });

    it('liefert leeren Text, wenn nichts übrig bleibt', () => {
        expect(bereinigeEinheit('')).toBe('');
        expect(bereinigeEinheit(null)).toBe('');
        expect(bereinigeEinheit(undefined)).toBe('');
        expect(bereinigeEinheit(' \u200B\t ')).toBe('');
    });

    it('bleibt bei langen Eingaben schnell (kein Rückverfolgen)', () => {
        const start = performance.now();
        bereinigeEinheit(`${' \t'.repeat(50_000)}x${'\u200B '.repeat(50_000)}`);
        expect(performance.now() - start).toBeLessThan(500);
    });
});

describe('gleicheEinheit', () => {
    it.each([
        ['lfm', 'm'], ['lfdm', 'Meter'], ['lfd. m', 'm'], ['Mtr.', 'm'],
        ['m2', 'm²'], ['qm', 'm²'], ['m3', 'm³'], ['cbm', 'm³'],
        ['St.', 'Stk'], ['Stck', 'Stk'], ['Stück', 'Stk'], ['Stueck', 'stk'],
        ['h', 'Std'], ['Std.', 'Std'], ['Stunden', 'Std'], ['Stunde', 'h'],
        ['Psch', 'psch'], ['pauschal', 'psch'], ['Pschl.', 'pausch'],
        ['ltr', 'l'], ['Liter', 'l'], ['Tage', 'Tag'], ['Set', 'Satz'],
    ])('„%s“ gilt wie „%s“', (a, b) => {
        expect(gleicheEinheit(a, b)).toBe(true);
        expect(gleicheEinheit(b, a)).toBe(true);
    });

    it('vergleicht fremde Einheiten ohne Groß-/Kleinschreibung, Punkte und Leerzeichen', () => {
        expect(gleicheEinheit('Sack', 'sack')).toBe(true);
        expect(gleicheEinheit('Sack.', ' Sack ')).toBe(true);
        expect(gleicheEinheit('Sack', 'Eimer')).toBe(false);
    });

    it('unterscheidet verschiedene Einheiten', () => {
        expect(gleicheEinheit('km', 'm')).toBe(false);
        expect(gleicheEinheit('m²', 'm')).toBe(false);
        expect(gleicheEinheit('Tag', 'Std')).toBe(false);
        expect(gleicheEinheit('Satz', 'Stk')).toBe(false);
    });
});
