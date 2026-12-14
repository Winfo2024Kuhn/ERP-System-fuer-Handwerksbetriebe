import { describe, expect, it } from 'vitest';
import { MAX_ZIELPFAD_LAENGE, sichererZielpfad } from './sichererZielpfad';

describe('sichererZielpfad: Rücksprung nach dem Anmelden nur auf eigene Seiten', () => {
    it.each([
        '/kalender',
        '/projekte?projektId=12&tab=dateien',
        '/kunden?kundeId=7&anruf=90#notizen',
        '/',
    ])('lässt den internen Pfad %s durch', pfad => {
        expect(sichererZielpfad(pfad)).toBe(pfad);
    });

    it.each([
        ['zweiter Schrägstrich', '//evil.example'],
        ['Schrägstrich und Rückstrich', '/\\evil.example'],
        ['fremde Adresse', 'https://evil.example'],
        ['Skript', 'javascript:alert(1)'],
        ['ohne Schrägstrich', 'kalender'],
        ['Anmeldeseite', '/login'],
        ['Anmeldeseite mit Weiter', '/login?weiter=%2Fkalender'],
        ['Anmeldeseite mit Unterpfad', '/login/irgendwas'],
        ['Zeilenumbruch', '/kalender\n//evil.example'],
        ['Tabulator', '/\t/evil.example'],
        ['Nullzeichen', '/kalender\u0000'],
        ['Löschzeichen', '/kalender\u007f'],
        ['leer', ''],
        ['nur Leerzeichen', '   '],
    ])('verwirft %s', (_name, wert) => {
        expect(sichererZielpfad(wert)).toBeNull();
    });

    it('verwirft fehlende Werte', () => {
        expect(sichererZielpfad(null)).toBeNull();
        expect(sichererZielpfad(undefined)).toBeNull();
        expect(sichererZielpfad(42)).toBeNull();
    });

    it('lässt genau die Höchstlänge durch und verwirft alles darüber', () => {
        const genau = '/' + 'a'.repeat(MAX_ZIELPFAD_LAENGE - 1);
        expect(sichererZielpfad(genau)).toBe(genau);
        expect(sichererZielpfad(genau + 'a')).toBeNull();
    });

    it('lässt Pfade durch, die nur mit „login“ beginnen', () => {
        expect(sichererZielpfad('/loginprotokoll')).toBe('/loginprotokoll');
    });
});
