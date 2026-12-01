import { describe, expect, it } from 'vitest';
import type { AusgangsGeschaeftsDokumentTyp } from '../../types';
import { kannGutschriftErstellen, loeschbarImProjekt, loeschbarInAnfrage } from './aktionsMenueRegeln';

// Nur Dummy-Daten: Typen und Zustände, keine Personen.

const entwurf = (typ: AusgangsGeschaeftsDokumentTyp) => ({
    typ, gebucht: false, storniert: false, versandDatum: undefined as string | undefined, digitalAngenommen: false,
});

describe('kannGutschriftErstellen', () => {
    it('gilt für gebuchte, nicht stornierte Rechnungen aller Arten', () => {
        for (const typ of ['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG'] as const) {
            expect(kannGutschriftErstellen({ ...entwurf(typ), gebucht: true })).toBe(true);
        }
    });

    it('gilt nicht für Entwürfe, stornierte Rechnungen, Gutschriften und Angebote', () => {
        expect(kannGutschriftErstellen(entwurf('RECHNUNG'))).toBe(false);
        expect(kannGutschriftErstellen({ ...entwurf('RECHNUNG'), gebucht: true, storniert: true })).toBe(false);
        expect(kannGutschriftErstellen({ ...entwurf('GUTSCHRIFT'), gebucht: true })).toBe(false);
        expect(kannGutschriftErstellen({ ...entwurf('ANGEBOT'), gebucht: true })).toBe(false);
    });
});

describe('loeschbarImProjekt', () => {
    it('erlaubt Entwürfe jeder Art außer Stornorechnungen', () => {
        for (const typ of ['ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'RECHNUNG', 'SCHLUSSRECHNUNG', 'GUTSCHRIFT'] as const) {
            expect(loeschbarImProjekt(entwurf(typ))).toBe(true);
        }
        expect(loeschbarImProjekt(entwurf('STORNO'))).toBe(false);
    });

    it('sperrt Gebuchtes, Versandtes, digital Angenommenes und Storniertes (GoBD)', () => {
        expect(loeschbarImProjekt({ ...entwurf('ANGEBOT'), gebucht: true })).toBe(false);
        expect(loeschbarImProjekt({ ...entwurf('ANGEBOT'), versandDatum: '2026-11-30' })).toBe(false);
        expect(loeschbarImProjekt({ ...entwurf('ANGEBOT'), digitalAngenommen: true })).toBe(false);
        expect(loeschbarImProjekt({ ...entwurf('ANGEBOT'), storniert: true })).toBe(false);
    });
});

describe('loeschbarInAnfrage', () => {
    it('erlaubt nur Entwürfe von Angeboten und Auftragsbestätigungen, keine Rechnungen oder Gutschriften', () => {
        expect(loeschbarInAnfrage(entwurf('ANGEBOT'))).toBe(true);
        expect(loeschbarInAnfrage(entwurf('AUFTRAGSBESTAETIGUNG'))).toBe(true);
        for (const typ of ['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG', 'GUTSCHRIFT', 'STORNO'] as const) {
            expect(loeschbarInAnfrage(entwurf(typ))).toBe(false);
        }
        expect(loeschbarInAnfrage({ ...entwurf('ANGEBOT'), versandDatum: '2026-11-30' })).toBe(false);
    });
});
