import { describe, expect, it } from 'vitest';
import type { KostenstelleVergleich, OrtHeatmapDto } from '../erfolgsanalyseTypen';
import {
    baueGeraeteDaten, baueKategorieDaten, baueKonversionDaten, baueKostenstellenDaten, baueOrteDaten, baueTrichterDaten,
} from './diagrammDaten';

const kostenstelle = (bezeichnung: string, summeDiesesJahr: number, summeVorjahr: number): KostenstelleVergleich =>
    ({ id: 1, bezeichnung, typ: 'GEMEINKOSTEN', summeDiesesJahr, summeVorjahr, anzahlDiesesJahr: 1 });
const ort = (name: string, plz: string, projekte = 1): OrtHeatmapDto => ({ ort: name, plz, projekte, umsatz: 0, anteil: 0 });

describe('ohne Daten gibt es kein Diagramm', () => {
    it.each([
        ['Kategorien', baueKategorieDaten], ['Orte', baueOrteDaten], ['Trichter', baueTrichterDaten], ['Geräte', baueGeraeteDaten],
    ])('%s: leere, fehlende und null-Liste', (_name, baue) => {
        expect(baue([])).toBeNull();
        expect(baue(undefined)).toBeNull();
        expect(baue(null)).toBeNull();
    });
});

describe('baueKategorieDaten', () => {
    it('setzt die Einheit in Klammern und stellt dieses vor letztes Jahr', () => {
        const daten = baueKategorieDaten([
            { kategorie: 'Geländer', letztesJahr: 40, diesesJahr: 55, verrechnungseinheit: 'm' },
            { kategorie: '', letztesJahr: 3, diesesJahr: 7 },
        ])!;
        expect(daten.labels).toEqual(['Geländer (m)', 'Unbekannt']);
        expect(daten.datasets.map(d => [d.label, d.data])).toEqual([['Dieses Jahr', [55, 7]], ['Letztes Jahr', [40, 3]]]);
    });
});

describe('baueKostenstellenDaten', () => {
    it('sortiert absteigend nach diesem Jahr, lässt leere weg und ändert die Eingabe nicht', () => {
        const eingabe = [kostenstelle('Büro', 1_000, 1_500), kostenstelle('Leer', 0, 0), kostenstelle('Nur Vorjahr', 0, 200), kostenstelle('Fuhrpark', 4_000, 0)];
        const daten = baueKostenstellenDaten(eingabe)!;
        expect(daten.labels).toEqual(['Fuhrpark', 'Büro', 'Nur Vorjahr']);
        expect(daten.datasets.map(d => d.data)).toEqual([[4_000, 1_000, 0], [0, 1_500, 200]]);
        expect(eingabe[0].bezeichnung).toBe('Büro');
    });

    it('gibt ohne Kosten nichts zurück und zählt fehlende Summen als 0', () => {
        expect(baueKostenstellenDaten([])).toBeNull();
        expect(baueKostenstellenDaten([kostenstelle('Leer', 0, 0)])).toBeNull();
        const ohneVorjahr = { ...kostenstelle('Neu', 50, 0), summeVorjahr: null as unknown as number };
        expect(baueKostenstellenDaten([ohneVorjahr])!.datasets[1].data).toEqual([0]);
    });
});

describe('baueOrteDaten', () => {
    it('nimmt höchstens zehn Orte und ersetzt fehlende Namen durch die PLZ', () => {
        const daten = baueOrteDaten([ort('Musterstadt', '12345', 9), ort('', '54321'), ort('', ''), ...Array.from({ length: 9 }, () => ort('X', ''))])!;
        expect(daten.labels).toHaveLength(10);
        expect(daten.labels.slice(0, 3)).toEqual(['Musterstadt', '54321', 'Unbekannt']);
        expect(daten.datasets[0].data[0]).toBe(9);
    });
});

describe('baueKonversionDaten', () => {
    const konversion = (anfragenGesamt: number, anfragenZuProjekt: number) => ({ jahr: 2026, anfragenGesamt, anfragenZuProjekt, conversionRate: 0 });

    it('teilt in beauftragt und offen, offen nie negativ', () => {
        expect(baueKonversionDaten(konversion(40, 25))!.datasets[0].data).toEqual([25, 15]);
        expect(baueKonversionDaten(konversion(2, 5))!.datasets[0].data).toEqual([5, 0]);
    });

    it('gibt ohne Anfragen nichts zurück', () => {
        expect(baueKonversionDaten(konversion(0, 0))).toBeNull();
        expect(baueKonversionDaten(undefined)).toBeNull();
    });
});

describe('Website', () => {
    it('beschriftet den Trichter, ersatzweise mit dem technischen Namen', () => {
        const daten = baueTrichterDaten([{ name: 'start', label: 'Geöffnet', count: 40 }, { name: 'gesendet', label: '', count: 3 }])!;
        expect(daten.labels).toEqual(['Geöffnet', 'gesendet']);
        expect(daten.datasets[0].data).toEqual([40, 3]);
    });

    it('nennt unbekannte Geräte „Unbekannt“', () => {
        const daten = baueGeraeteDaten([{ device: 'Handy', count: 8 }, { device: '', count: 3 }])!;
        expect(daten.labels).toEqual(['Handy', 'Unbekannt']);
        expect(daten.datasets[0].data).toEqual([8, 3]);
    });
});
