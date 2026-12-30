import { describe, expect, it } from 'vitest';
import type { Konfiguration } from '../../../../features/monatsabschluss/types';
import { teilAusMeldung, zeiterfassungThemen } from './zeiterfassungStand';
import { alleThemen } from '../../../themen/themen';

const LEER = { start: null, resturlaub: null, eintrittsjahr: null, steuerberater: null, datev: null, zugang: null, zeitkorrekturen: null, wareneingang: null };
const datev = (teil: Partial<Konfiguration>) => ({ beraterNr: '1234', mandantenNr: '1', stundenart: 'SOLL', ...teil }) as Konfiguration;
const stand = (daten: Partial<Parameters<typeof zeiterfassungThemen>[0]>, id: string) =>
    alleThemen(zeiterfassungThemen({ ...LEER, ...daten })).find((t) => t.id === id)?.stand;

describe('zeiterfassungThemen', () => {
    it('ordnet die Themen in drei Gruppen', () => {
        expect(zeiterfassungThemen(LEER).map((g) => [g.titel, g.eintraege.map((e) => e.id)])).toEqual([
            ['Arbeitszeit und Urlaub', ['start', 'resturlaub', 'eintrittsjahr', 'zeitkorrekturen']],
            ['Steuerbüro', ['steuerberater', 'datev']],
            ['Handy-App', ['handy', 'unterwegs', 'wareneingang']],
        ]);
    });

    it('lässt die Zeile weg, solange etwas nicht geladen ist', () => {
        expect(alleThemen(zeiterfassungThemen(LEER)).every((t) => t.stand === undefined)).toBe(true);
    });

    it('zeigt den Stand in Worten', () => {
        expect(stand({ start: { eingefuehrtAm: '2025-03-01' } }, 'start')).toBe('seit 01.03.2025');
        expect(stand({ start: { eingefuehrtAm: null } }, 'start')).toBe('kein Datum festgelegt');
        expect(stand({ resturlaub: { verfaellt: true, tag: 31, monat: 3 } }, 'resturlaub')).toBe('verfällt nach dem 31. März');
        expect(stand({ resturlaub: { verfaellt: false, tag: 31, monat: 3 } }, 'resturlaub')).toBe('verfällt nicht');
        expect(stand({ eintrittsjahr: { mehrurlaubAnteilig: true } }, 'eintrittsjahr')).toBe('immer anteilig');
        expect(stand({ eintrittsjahr: { mehrurlaubAnteilig: false } }, 'eintrittsjahr')).toBe('voll bei Eintritt bis 1. Juli');
        expect(stand({ zeitkorrekturen: { nachtraeglichErlaubt: false } }, 'zeitkorrekturen')).toBe('nur am selben Tag');
        expect(stand({ zeitkorrekturen: { nachtraeglichErlaubt: true } }, 'zeitkorrekturen')).toBe('auch nachträglich');
        expect(stand({ steuerberater: { stundenart: null } }, 'steuerberater')).toBe('noch nicht festgelegt');
        expect(stand({ steuerberater: { stundenart: 'IST' } }, 'steuerberater')).toBe('Iststunden');
        expect(stand({ datev: datev({}) }, 'datev')).toBe('Soll-Stunden');
        expect(stand({ datev: datev({ mandantenNr: '' }) }, 'datev')).toBe('Nummern fehlen noch');
        expect(stand({ zugang: { funnelFreigegeben: false } }, 'unterwegs')).toBe('mit der Tailscale-App');
        expect(stand({ zugang: { funnelFreigegeben: true } }, 'unterwegs')).toBe('über Tailscale Funnel');
        expect(stand({ wareneingang: { erweitert: false } }, 'wareneingang')).toBe('nur Lieferschein scannen');
        expect(stand({ wareneingang: { erweitert: true } }, 'wareneingang')).toBe('erweiterte Kontrolle');
    });
});

describe('teilAusMeldung', () => {
    it('erkennt, in welchem Teil der DATEV-Fehler steckt', () => {
        expect(teilAusMeldung('Beraternummer: Bitte 4 bis 7 Ziffern …')).toBe('zugang');
        expect(teilAusMeldung('Mandantennummer: …')).toBe('zugang');
        expect(teilAusMeldung('Lohnart für Urlaub: Bitte …')).toBe('lohnarten');
        expect(teilAusMeldung('Eine Personalnummer ist mehrfach vergeben.')).toBe('mitarbeiter');
        expect(teilAusMeldung('Die DATEV-Einstellungen wurden geändert. Bitte neu laden.')).toBeNull();
    });
});
