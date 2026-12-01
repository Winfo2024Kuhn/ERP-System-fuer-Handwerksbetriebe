import { describe, expect, it } from 'vitest';
import {
    kannNeueRechnungAusStorno,
    kannStornieren,
    vorgaengerTypIn,
    stornoFehlermeldung,
    stornoFrage,
    stornoErfolgText,
} from './stornoRegeln';

// Nur Dummy-Daten: Nummern und Typen, keine Personen.
const rechnung = { id: 14, dokumentNummer: 'RE-2026-014', typ: 'RECHNUNG' as const, gebucht: true, storniert: false };

describe('kannStornieren', () => {
    it('erlaubt gebuchte Rechnungen aller Arten und Gutschriften', () => {
        for (const typ of ['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG', 'GUTSCHRIFT'] as const) {
            expect(kannStornieren({ ...rechnung, typ })).toBe(true);
        }
    });

    it('sperrt Entwürfe, schon stornierte Belege und andere Arten', () => {
        expect(kannStornieren({ ...rechnung, gebucht: false })).toBe(false);
        expect(kannStornieren({ ...rechnung, storniert: true })).toBe(false);
        expect(kannStornieren({ ...rechnung, typ: 'STORNO' })).toBe(false);
        expect(kannStornieren({ ...rechnung, typ: 'ANGEBOT' })).toBe(false);
    });
});

describe('kannNeueRechnungAusStorno', () => {
    const storniert = { ...rechnung, storniert: true };

    it('gilt für stornierte Rechnungen aller Arten', () => {
        for (const typ of ['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG'] as const) {
            expect(kannNeueRechnungAusStorno({ ...storniert, typ })).toBe(true);
        }
    });

    it('gilt nicht für nicht stornierte Rechnungen, Gutschriften und Stornobelege ohne Rechnung davor', () => {
        expect(kannNeueRechnungAusStorno(rechnung)).toBe(false);
        expect(kannNeueRechnungAusStorno({ ...storniert, typ: 'GUTSCHRIFT' })).toBe(false);
        expect(kannNeueRechnungAusStorno({ ...rechnung, typ: 'STORNO' })).toBe(false);
    });

    it('gilt für die Stornorechnung einer Rechnung, nicht für das Storno einer Gutschrift', () => {
        const storno = { ...rechnung, typ: 'STORNO' as const, storniert: false };
        for (const typ of ['RECHNUNG', 'TEILRECHNUNG', 'ABSCHLAGSRECHNUNG', 'SCHLUSSRECHNUNG'] as const) {
            expect(kannNeueRechnungAusStorno(storno, typ)).toBe(true);
        }
        expect(kannNeueRechnungAusStorno(storno, 'GUTSCHRIFT')).toBe(false);
        expect(kannNeueRechnungAusStorno(storno, undefined)).toBe(false);
    });

    it('der Vorgänger zählt nur bei Stornobelegen', () => {
        expect(kannNeueRechnungAusStorno(rechnung, 'RECHNUNG')).toBe(false);
    });
});

describe('stornoFrage', () => {
    it('fragt bei Rechnungen nach der Stornorechnung', () => {
        const frage = stornoFrage(rechnung);
        expect(frage.title).toBe('Rechnung stornieren');
        expect(frage.message).toContain('RE-2026-014');
        expect(frage.message).toContain('Stornorechnung');
        expect(frage.variant).toBe('danger');
        expect(frage.confirmLabel).toBe('Stornieren');
    });

    it('erklärt bei Gutschriften, dass der offene Betrag wieder steigt', () => {
        const frage = stornoFrage({ ...rechnung, typ: 'GUTSCHRIFT', dokumentNummer: 'GS-2026-002' });
        expect(frage.title).toBe('Gutschrift stornieren');
        expect(frage.message).toContain('GS-2026-002');
        expect(frage.message).toContain('Stornobeleg');
    });
});

describe('stornoErfolgText', () => {
    it('nennt den neuen Beleg', () => {
        expect(stornoErfolgText(false, 'ST-2026-001')).toBe('Stornorechnung ST-2026-001 wurde erstellt');
        expect(stornoErfolgText(true, 'ST-2026-002')).toBe('Storno ST-2026-002 zur Gutschrift wurde erstellt');
    });
});

describe('stornoFehlermeldung', () => {
    it('liest die Meldung aus JSON { message }', () => {
        expect(stornoFehlermeldung('{"message":"Die Rechnung ist schon storniert."}'))
            .toBe('Stornierung fehlgeschlagen: Die Rechnung ist schon storniert.');
    });

    it('nimmt reinen Text, wie ihn ältere Fehler schicken', () => {
        expect(stornoFehlermeldung('  Rechnung nicht gebucht  ')).toBe('Stornierung fehlgeschlagen: Rechnung nicht gebucht');
    });

    it('fällt ohne lesbare Meldung auf den Ersatztext zurück', () => {
        expect(stornoFehlermeldung('')).toBe('Stornierung fehlgeschlagen');
        expect(stornoFehlermeldung('{"status":500}')).toBe('Stornierung fehlgeschlagen');
        expect(stornoFehlermeldung('{"message":42}')).toBe('Stornierung fehlgeschlagen');
        expect(stornoFehlermeldung('null')).toBe('Stornierung fehlgeschlagen');
    });
});

describe('vorgaengerTypIn', () => {
    const liste = [{ id: 14, typ: 'RECHNUNG' as const }, { id: 16, typ: 'GUTSCHRIFT' as const }];

    it('findet die Art des Vorgängers in der geladenen Liste', () => {
        expect(vorgaengerTypIn({ vorgaengerId: 14 }, liste)).toBe('RECHNUNG');
        expect(vorgaengerTypIn({ vorgaengerId: 16 }, liste)).toBe('GUTSCHRIFT');
    });

    it('liefert nichts ohne Vorgänger oder wenn er nicht geladen ist', () => {
        expect(vorgaengerTypIn({}, liste)).toBeUndefined();
        expect(vorgaengerTypIn({ vorgaengerId: 99 }, liste)).toBeUndefined();
    });
});
