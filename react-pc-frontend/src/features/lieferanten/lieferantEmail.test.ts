import { describe, expect, it } from 'vitest';
import { domainDerHauptEmail, kundenEmailsMitHaupt, pruefeHauptEmail, teileKundenEmails } from './lieferantEmail';

describe('teileKundenEmails', () => {
    it('nimmt den ersten Eintrag als Haupt-E-Mail, den Rest als weitere Adressen', () => {
        expect(teileKundenEmails(['info@musterstahl.example', 'sst@musterstahl.example']))
            .toEqual({ haupt: 'info@musterstahl.example', weitere: ['sst@musterstahl.example'] });
    });

    it('kommt ohne Adressen aus', () => {
        expect(teileKundenEmails(undefined)).toEqual({ haupt: '', weitere: [] });
        expect(teileKundenEmails([])).toEqual({ haupt: '', weitere: [] });
    });
});

describe('kundenEmailsMitHaupt', () => {
    it('stellt die Haupt-E-Mail vor die weiteren Adressen', () => {
        expect(kundenEmailsMitHaupt(' info@musterstahl.example ', ['sst@musterstahl.example']))
            .toEqual(['info@musterstahl.example', 'sst@musterstahl.example']);
    });

    it('lässt keine weitere Adresse nach vorn rutschen, wenn die Haupt-E-Mail leer ist', () => {
        expect(kundenEmailsMitHaupt('   ', ['sst@musterstahl.example'])).toEqual(['sst@musterstahl.example']);
        expect(kundenEmailsMitHaupt('', [])).toEqual([]);
    });

    it('führt die Haupt-E-Mail nicht doppelt, auch bei anderer Schreibweise', () => {
        expect(kundenEmailsMitHaupt('info@musterstahl.example', ['INFO@musterstahl.example', 'sst@musterstahl.example']))
            .toEqual(['info@musterstahl.example', 'sst@musterstahl.example']);
    });
});

describe('pruefeHauptEmail', () => {
    it('lässt ein leeres Feld und eine gültige Adresse durch', () => {
        expect(pruefeHauptEmail('')).toBeNull();
        expect(pruefeHauptEmail(' info@musterstahl.example ')).toBeNull();
    });

    it('erklärt eine ungültige Adresse mit Beispiel', () => {
        const meldung = 'Die Haupt-E-Mail sieht nicht richtig aus (Beispiel: info@firma.de).';
        expect(pruefeHauptEmail('info@musterstahl')).toBe(meldung);
        expect(pruefeHauptEmail('info@a.de, sst@a.de')).toBe(meldung);
        expect(pruefeHauptEmail('<img src=x onerror=alert(1)>@a.de')).toBe(meldung);
    });

    it('lehnt zu lange Adressen ab', () => {
        expect(pruefeHauptEmail(`${'a'.repeat(251)}@a.de`)).toBe('Die Haupt-E-Mail ist zu lang (höchstens 255 Zeichen).');
    });
});

describe('domainDerHauptEmail', () => {
    it('zieht die Domain aus der ersten Adresse, klein geschrieben', () => {
        expect(domainDerHauptEmail(['Info@Musterstahl.EXAMPLE', 'sst@anders.de'])).toBe('musterstahl.example');
    });

    it('liefert nichts ohne gültige Haupt-E-Mail', () => {
        expect(domainDerHauptEmail(undefined)).toBe('');
        expect(domainDerHauptEmail([])).toBe('');
        expect(domainDerHauptEmail(['keine-adresse'])).toBe('');
    });

    it('liefert nichts bei Freemail-Anbietern: Mitarbeiter teilen dort keine Endung', () => {
        expect(domainDerHauptEmail(['max.mustermann@gmail.com'])).toBe('');
    });
});
