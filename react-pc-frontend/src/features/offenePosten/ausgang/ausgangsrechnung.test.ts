import { describe, expect, it } from 'vitest';
import type { OffenerPosten } from '../../../types';
import { gruppiereRechnungen, mahnstufeLabel, mussGedrucktWerden, zumDruckenAnzahl } from './ausgangsrechnung';

const rechnung: OffenerPosten = { id: 7, rechnungsnummer: 'RE-2026-001', bezahlt: false, mahnung: false };
const mahnung: OffenerPosten = {
    id: 70, rechnungsnummer: 'RE-2026-001-Z', bezahlt: false, mahnung: true, mahnstufe: 'ZAHLUNGSERINNERUNG', referenzDokumentId: 7,
};

describe('mussGedrucktWerden', () => {
    it('gilt nicht mehr, wenn der Brief von Hand per E-Mail rausging', () => {
        expect(mussGedrucktWerden({ ...mahnung, perPost: true, gedrucktAm: null, emailVersandDatum: '2026-12-03' })).toBe(false);
    });

    it('gilt nur für Mahnungen per Post ohne Druckdatum', () => {
        expect(mussGedrucktWerden({ ...mahnung, perPost: true, gedrucktAm: null })).toBe(true);
        expect(mussGedrucktWerden({ ...mahnung, perPost: true, gedrucktAm: '2026-12-28' })).toBe(false);
        expect(mussGedrucktWerden({ ...mahnung, perPost: false, gedrucktAm: null })).toBe(false);
        // Ältere Antwort ohne die Felder
        expect(mussGedrucktWerden(mahnung)).toBe(false);
    });
});

describe('zumDruckenAnzahl', () => {
    it('zählt die ungedruckten Mahnungen aller Rechnungen', () => {
        const gruppen = gruppiereRechnungen([
            rechnung,
            { ...mahnung, perPost: true, gedrucktAm: '2026-12-01' },
            { ...mahnung, id: 71, perPost: true, gedrucktAm: null },
            { ...mahnung, id: 72 },
            { ...mahnung, id: 73, perPost: true, gedrucktAm: null, emailVersandDatum: '2026-12-03' },
        ]);
        expect(gruppen).toHaveLength(1);
        expect(zumDruckenAnzahl(gruppen)).toBe(1);
        expect(zumDruckenAnzahl([])).toBe(0);
    });
});

describe('mahnstufeLabel', () => {
    it('nennt die Stufe, sonst „Mahnung“', () => {
        expect(mahnstufeLabel(mahnung)).toBe('Zahlungserinnerung');
        expect(mahnstufeLabel({ mahnstufe: undefined })).toBe('Mahnung');
    });
});
