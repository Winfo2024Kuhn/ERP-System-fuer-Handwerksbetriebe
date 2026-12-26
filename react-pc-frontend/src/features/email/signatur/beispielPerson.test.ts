import { describe, expect, it } from 'vitest';
import { mitBeispielPerson } from './beispielPerson';
import { leereSignaturDaten } from './signaturDaten';
import { istErlaubtesBildDataUri } from './signaturSicherheit';

const STANDARD = { ...leereSignaturDaten(), firma: 'Mustermann Metallbau GmbH', telefon: '0931 123456' };

describe('mitBeispielPerson', () => {
    it('setzt Max Mustermann ein und lässt die Firmenangaben stehen', () => {
        const daten = mitBeispielPerson(STANDARD, { handy: false, festnetz: false });
        expect(daten).toMatchObject({ name: 'Max Mustermann', firma: 'Mustermann Metallbau GmbH', telefon: '0931 123456', mobil: '' });
        expect(istErlaubtesBildDataUri(daten.fotoUrl)).toBe(true);
    });

    it('zeigt eigene Nummern nur bei eingeschalteten Schaltern', () => {
        const daten = mitBeispielPerson(STANDARD, { handy: true, festnetz: true });
        expect(daten.mobil).toBe('0171 1234567');
        expect(daten.telefon).toBe('0931 123456-12');
    });
});
