import { describe, expect, it } from 'vitest';
import { adresseAus, bekannteDomain, praefixAus, praefixEingabe, praefixFuerDomain, startWahl } from './ansprechpartnerEmail';

const DOMAIN = 'musterstahl.example';
const HANDEL = 'musterstahl-handel.example';
const ZWEI = [DOMAIN, HANDEL];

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
    it('übernimmt normale Eingaben, entfernt Leerzeichen und behält die gewählte Endung', () => {
        expect(praefixEingabe('max mustermann', DOMAIN, [DOMAIN])).toEqual({ modus: 'praefix', praefix: 'maxmustermann', domain: DOMAIN });
        expect(praefixEingabe('max', HANDEL, ZWEI)).toEqual({ modus: 'praefix', praefix: 'max', domain: HANDEL });
    });

    it('schneidet ein getipptes @ samt passender Domain ab', () => {
        expect(praefixEingabe('max@', DOMAIN, [DOMAIN])).toEqual({ modus: 'praefix', praefix: 'max', domain: DOMAIN });
        expect(praefixEingabe('max@Musterstahl.example', DOMAIN, [DOMAIN])).toEqual({ modus: 'praefix', praefix: 'max', domain: DOMAIN });
    });

    it('wählt bei einer eingefügten Adresse mit anderer bekannter Endung diese Endung aus', () => {
        expect(praefixEingabe('max@Musterstahl-Handel.example', DOMAIN, ZWEI)).toEqual({ modus: 'praefix', praefix: 'max', domain: HANDEL });
    });

    it('schaltet bei einer eingefügten Adresse mit unbekannter Domain auf das freie Feld', () => {
        expect(praefixEingabe(' max@anders.example ', DOMAIN, ZWEI)).toEqual({ modus: 'frei', email: 'max@anders.example' });
    });
});

describe('bekannteDomain', () => {
    it('findet die passende Endung aus der Liste, unabhängig von der Schreibweise', () => {
        expect(bekannteDomain('max@Musterstahl-Handel.example', ZWEI)).toBe(HANDEL);
        expect(bekannteDomain('max@musterstahl.example', ZWEI)).toBe(DOMAIN);
    });

    it('liefert null bei unbekannter Endung oder ohne Adresse', () => {
        expect(bekannteDomain('max@anders.example', ZWEI)).toBeNull();
        expect(bekannteDomain('max@sub.musterstahl.example', ZWEI)).toBeNull();
        expect(bekannteDomain('', ZWEI)).toBeNull();
        expect(bekannteDomain('max', ZWEI)).toBeNull();
    });
});

describe('praefixFuerDomain', () => {
    it('behält den Teil vor dem @ beim Zurückschalten', () => {
        expect(praefixFuerDomain('max@anders.de')).toBe('max');
        expect(praefixFuerDomain('max')).toBe('max');
        expect(praefixFuerDomain('')).toBe('');
    });
});

describe('startWahl', () => {
    it('beginnt leer mit der Haupt-Endung (erste der Liste)', () => {
        expect(startWahl('', ZWEI)).toEqual({ modus: 'praefix', domain: DOMAIN });
    });

    it('wählt beim Bearbeiten die Endung, zu der die gespeicherte Adresse passt', () => {
        expect(startWahl('max@musterstahl-handel.example', ZWEI)).toEqual({ modus: 'praefix', domain: HANDEL });
        expect(startWahl('max@musterstahl.example', [DOMAIN])).toEqual({ modus: 'praefix', domain: DOMAIN });
    });

    it('beginnt frei bei unbekannter Endung, mit der Haupt-Endung für den Rückweg', () => {
        expect(startWahl('max@anders.example', ZWEI)).toEqual({ modus: 'frei', domain: DOMAIN });
    });

    it('beginnt frei ohne bekannte Endungen', () => {
        expect(startWahl('', [])).toEqual({ modus: 'frei', domain: '' });
        expect(startWahl('max@musterstahl.example', [])).toEqual({ modus: 'frei', domain: '' });
    });
});
