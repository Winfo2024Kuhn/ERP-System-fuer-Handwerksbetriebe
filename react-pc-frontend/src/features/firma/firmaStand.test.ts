import { describe, expect, it } from 'vitest';
import { firmenEntwurf } from './firmaEntwurf';
import { firmaStand } from './firmaStand';
import type { Firmeninformation } from './firmaTypen';

/** Dummy-Daten (DSGVO): Mustermann Metallbau. */
const stand = (teil: Partial<Firmeninformation> = {}) => firmaStand(firmenEntwurf({ id: 1, ...teil } as Firmeninformation));

describe('firmaStand', () => {
    it('zeigt kurz, was eingetragen ist', () => {
        expect(stand({
            firmenname: 'Mustermann Metallbau', ort: 'Musterstadt', email: 'info@example.org', telefon: '0123 456', logoDateiname: 'logo.png',
            steuernummer: '123/456', bankName: 'Musterbank', iban: 'DE02 1203 0000 0000 2020 51', mahnverfahrenAktiv: true,
        })).toEqual({
            anschrift: 'Musterstadt', kontakt: 'info@example.org', logo: 'Logo hinterlegt',
            steuer: 'Mit Umsatzsteuer', bank: 'Musterbank', mahnverfahren: 'Eingeschaltet',
        });
    });

    it('nennt, was fehlt', () => {
        expect(stand()).toEqual({
            anschrift: 'Firmenname fehlt', kontakt: 'Noch nichts eingetragen', logo: 'Kein Logo',
            steuer: 'Steuernummer fehlt', bank: 'IBAN fehlt', mahnverfahren: 'Ausgeschaltet',
        });
        expect(stand({ firmenname: 'Mustermann Metallbau' }).anschrift).toBe('Ort fehlt');
        expect(stand({ bankName: 'Musterbank' }).bank).toBe('IBAN fehlt');
    });

    it('nimmt Telefon ohne E-Mail, IBAN-Ende ohne Bankname und Kleinunternehmer vor der Steuernummer', () => {
        expect(stand({ telefon: '0123 456' }).kontakt).toBe('0123 456');
        expect(stand({ iban: 'DE02 1203 0000 0000 2020 51' }).bank).toBe('IBAN endet auf 2051');
        expect(stand({ kleinunternehmer: true, steuernummer: '123/456' }).steuer).toBe('Kleinunternehmer');
        expect(stand({ ustIdNr: 'DE123456789' }).steuer).toBe('Mit Umsatzsteuer');
    });
});
