import { describe, expect, it } from 'vitest';
import { adresseAus, praefixAus, praefixEingabe, praefixFuerDomain, startModus } from './ansprechpartnerEmail';

const DOMAIN = 'musterstahl.example';

describe('adresseAus', () => {
    it('setzt Teil vor dem @ und Domain zusammen', () => {
        expect(adresseAus('max.mustermann', DOMAIN)).toBe('max.mustermann@musterstahl.example');
        expect(adresseAus('  max  ', DOMAIN)).toBe('max@musterstahl.example');
    });

    it('liefert nichts, solange der Teil vor dem @ leer ist', () => {
        expect(adresseAus('', DOMAIN)).toBe('');
        expect(adresseAus('   ', DOMAIN)).toBe('');
    });
});

describe('praefixAus', () => {
    it('liefert den Teil vor dem @, wenn die Adresse zur Domain passt', () => {
        expect(praefixAus('max.mustermann@musterstahl.example', DOMAIN)).toBe('max.mustermann');
        expect(praefixAus('Max@Musterstahl.EXAMPLE', DOMAIN)).toBe('Max');
    });

    it('liefert null bei fremder Domain, leerer Adresse oder ohne Domain', () => {
        expect(praefixAus('max@anders.de', DOMAIN)).toBeNull();
        expect(praefixAus('max@sub.musterstahl.example', DOMAIN)).toBeNull();
        expect(praefixAus('', DOMAIN)).toBeNull();
        expect(praefixAus('max@musterstahl.example', '')).toBeNull();
    });
});

describe('praefixEingabe', () => {
    it('übernimmt normale Eingaben und entfernt Leerzeichen', () => {
        expect(praefixEingabe('max mustermann', DOMAIN)).toEqual({ modus: 'praefix', praefix: 'maxmustermann' });
    });

    it('schneidet ein getipptes @ samt passender Domain ab', () => {
        expect(praefixEingabe('max@', DOMAIN)).toEqual({ modus: 'praefix', praefix: 'max' });
        expect(praefixEingabe('max@Musterstahl.Example', DOMAIN)).toEqual({ modus: 'praefix', praefix: 'max' });
    });

    it('schaltet bei einer eingefügten Adresse mit fremder Domain auf das freie Feld', () => {
        expect(praefixEingabe(' max@anders.de ', DOMAIN)).toEqual({ modus: 'frei', email: 'max@anders.de' });
    });
});

describe('praefixFuerDomain', () => {
    it('behält den Teil vor dem @ beim Zurückschalten', () => {
        expect(praefixFuerDomain('max@anders.de')).toBe('max');
        expect(praefixFuerDomain('max')).toBe('max');
        expect(praefixFuerDomain('')).toBe('');
    });
});

describe('startModus', () => {
    it('beginnt mit dem Teil vor dem @, wenn es eine Domain gibt und die Adresse passt oder leer ist', () => {
        expect(startModus('', DOMAIN)).toBe('praefix');
        expect(startModus('max@musterstahl.example', DOMAIN)).toBe('praefix');
    });

    it('beginnt frei bei fremder Domain oder ohne Haupt-E-Mail', () => {
        expect(startModus('max@anders.de', DOMAIN)).toBe('frei');
        expect(startModus('', '')).toBe('frei');
    });
});
