import { describe, expect, it } from 'vitest';
import { werteAusVorschlag, zeitraumAusVorschlag } from './lohnVorschlag';
import type { LohnVorschlag } from './lohnabrechnungApi';

const HEUTE = new Date(2026, 10, 20); // 20.11.2026

const vorschlag = (teil: Partial<LohnVorschlag> = {}): LohnVorschlag => ({
    kiVerfuegbar: true, seitenGesamt: 12, seiten: '3-4', bruttolohn: 2879.8, monat: 10, jahr: 2026,
    gefundenerName: 'Max Mustermann', hinweis: null, ...teil,
});

describe('werteAusVorschlag', () => {
    it('übernimmt Bruttolohn im deutschen Format und die Seiten in unberührte Felder', () => {
        expect(werteAusVorschlag(vorschlag(), [])).toEqual({ bruttolohn: '2.879,80', seiten: '3-4' });
    });

    it('lässt Felder stehen, die der Nutzer selbst geändert hat', () => {
        expect(werteAusVorschlag(vorschlag(), ['bruttolohn'])).toEqual({ seiten: '3-4' });
        expect(werteAusVorschlag(vorschlag(), ['seiten', 'bruttolohn'])).toEqual({});
    });

    it('übernimmt nichts, was die KI nicht gelesen hat', () => {
        expect(werteAusVorschlag(vorschlag({ seiten: null, bruttolohn: null }), [])).toEqual({});
    });
});

describe('zeitraumAusVorschlag', () => {
    const frei = { zeitraumFest: false, jahrFest: false, jahr: 2026, heute: HEUTE, beruehrt: [] as const };

    it('übernimmt Monat und Jahr, wenn der Zeitraum frei ist', () => {
        expect(zeitraumAusVorschlag(vorschlag(), frei)).toEqual({ jahr: 2026, monat: 10 });
    });

    it('übernimmt nichts bei festem Zeitraum oder vom Nutzer gewähltem Monat', () => {
        expect(zeitraumAusVorschlag(vorschlag(), { ...frei, zeitraumFest: true })).toBeNull();
        expect(zeitraumAusVorschlag(vorschlag(), { ...frei, beruehrt: ['zeitraum'] })).toBeNull();
    });

    it('übernimmt bei festem Jahr nur den Monat und nur im selben Jahr', () => {
        expect(zeitraumAusVorschlag(vorschlag(), { ...frei, jahrFest: true })).toEqual({ jahr: 2026, monat: 10 });
        expect(zeitraumAusVorschlag(vorschlag({ jahr: 2025 }), { ...frei, jahrFest: true })).toBeNull();
    });

    it('übernimmt keinen Monat in der Zukunft und keinen außerhalb der Auswahl', () => {
        expect(zeitraumAusVorschlag(vorschlag({ monat: 12 }), frei)).toBeNull();
        expect(zeitraumAusVorschlag(vorschlag({ jahr: 2015 }), frei)).toBeNull();
        expect(zeitraumAusVorschlag(vorschlag({ monat: 13 }), frei)).toBeNull();
        expect(zeitraumAusVorschlag(vorschlag({ monat: null }), frei)).toBeNull();
    });
});
