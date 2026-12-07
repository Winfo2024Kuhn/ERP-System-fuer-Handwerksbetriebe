import { describe, expect, it } from 'vitest';
import {
    bescheidGeaendert, jahrOptionen, jahrZulaessig, lohnsummeVorbelegung, pruefeBescheid, satzAusEingaben, startWerte, vorschlagAnwenden,
} from './bgBescheidRegeln';
import type { BgBescheid, BgJahr } from './bgBeitragTypen';

const HEUTE = new Date(2026, 3, 12);
const pdf = new File(['%PDF'], 'BGHM-Bescheid-2025.pdf', { type: 'application/pdf' });
const BESCHEID: BgBescheid = {
    id: 7, jahr: 2025, beitrag: 3786, lohnsumme: 176900, satzProzent: 2.1402, pdfName: 'BGHM-Bescheid-2025.pdf',
    eingetragenAm: '2026-04-12T09:30:00', geaendertAm: '2026-04-12T09:30:00', anzahlFassungen: 0,
};
const jahr = (j: number, lohnsummeErp: number, bescheid: BgBescheid | null = null): BgJahr =>
    ({ jahr: j, lohnsummeErp, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 0, bescheid });

describe('satzAusEingaben', () => {
    it('rechnet Beitrag durch Lohnsumme mal 100', () => {
        expect(satzAusEingaben('3.786,00', '176.900,00')).toBeCloseTo(2.1402, 4);
    });
    it('gibt null bei fehlenden oder unbrauchbaren Werten', () => {
        expect(satzAusEingaben('', '176900')).toBeNull();
        expect(satzAusEingaben('3786', '0')).toBeNull();
        expect(satzAusEingaben('abc', '176900')).toBeNull();
    });
});

describe('Vorbelegung', () => {
    it('nimmt beim Eintragen das Vorjahr, die Lohnsumme kommt erst mit dem geladenen Jahr', () => {
        expect(startWerte(null, null, HEUTE)).toEqual({ jahr: '2025', beitrag: '', lohnsumme: '' });
    });
    it('nimmt das Jahr der Zeile, wenn eins vorgegeben ist', () => {
        expect(startWerte(null, 2026, HEUTE).jahr).toBe('2026');
    });
    it('belegt die Lohnsumme mit den Löhnen laut Lohnabrechnungen vor', () => {
        expect(lohnsummeVorbelegung(jahr(2025, 176900))).toBe('176.900,00');
    });
    it('lässt die Lohnsumme ohne Löhne leer', () => {
        expect(lohnsummeVorbelegung(jahr(2025, 0))).toBe('');
        expect(lohnsummeVorbelegung(null)).toBe('');
    });
    it('übernimmt beim Korrigieren die gespeicherten Werte', () => {
        expect(startWerte(BESCHEID, null, HEUTE)).toEqual({ jahr: '2025', beitrag: '3.786,00', lohnsumme: '176.900,00' });
    });
    it('bietet Jahre von nächstem Jahr bis 2000 an, neueste zuerst', () => {
        const optionen = jahrOptionen(HEUTE);
        expect(optionen[0].value).toBe('2027');
        expect(optionen.at(-1)?.value).toBe('2000');
        expect(optionen).toHaveLength(28);
    });
});

describe('jahrZulaessig', () => {
    it('gibt das Jahr nur zurück, wenn der Server es annimmt', () => {
        expect(jahrZulaessig('2025', HEUTE)).toBe(2025);
        expect(jahrZulaessig('2027', HEUTE)).toBe(2027);
        expect(jahrZulaessig('2028', HEUTE)).toBeNull();
        expect(jahrZulaessig('1999', HEUTE)).toBeNull();
        expect(jahrZulaessig('', HEUTE)).toBeNull();
    });
});

describe('pruefeBescheid', () => {
    const werte = { jahr: '2025', beitrag: '3.786,00', lohnsumme: '176.900' };

    it('liefert die Werte für den Server', () => {
        expect(pruefeBescheid(werte, pdf, true, HEUTE)).toEqual({ ok: true, werte: { jahr: 2025, beitrag: 3786, lohnsumme: 176900 } });
    });
    it('verlangt beim Eintragen eine PDF, beim Korrigieren nicht', () => {
        const ohne = pruefeBescheid(werte, null, true, HEUTE);
        expect(ohne.ok).toBe(false);
        expect(!ohne.ok && ohne.fehler.datei).toBe('Bitte den Bescheid als PDF anhängen.');
        expect(pruefeBescheid(werte, null, false, HEUTE).ok).toBe(true);
    });
    it('meldet leere, falsche und zu große Beträge am Feld', () => {
        const leer = pruefeBescheid({ ...werte, beitrag: '', lohnsumme: '0' }, pdf, true, HEUTE);
        expect(!leer.ok && leer.fehler).toMatchObject({
            beitrag: 'Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).',
            lohnsumme: 'Bitte die Lohnsumme laut Bescheid eintragen (größer als 0 €).',
        });
        const gross = pruefeBescheid({ ...werte, beitrag: '10000000' }, pdf, true, HEUTE);
        expect(!gross.ok && gross.fehler.beitrag).toBe('Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).');
        const cent = pruefeBescheid({ ...werte, lohnsumme: '1,234' }, pdf, true, HEUTE);
        expect(!cent.ok && cent.fehler.lohnsumme).toBe('Bitte die Lohnsumme mit höchstens zwei Nachkommastellen eingeben.');
    });
    it('lässt nur Jahre von 2000 bis nächstes Jahr zu', () => {
        const falsch = pruefeBescheid({ ...werte, jahr: '1999' }, pdf, true, HEUTE);
        expect(!falsch.ok && falsch.fehler.jahr).toBe('Bitte ein Jahr zwischen 2000 und 2027 angeben.');
        expect(pruefeBescheid({ ...werte, jahr: '2027' }, pdf, true, HEUTE).ok).toBe(true);
    });
});

describe('vorschlagAnwenden', () => {
    const vorschlag = { kiVerfuegbar: true, jahr: 2025, beitrag: 3786, lohnsumme: 176900, hinweis: null };

    it('füllt leere und noch nicht selbst geänderte Felder', () => {
        const r = vorschlagAnwenden({ jahr: '2025', beitrag: '', lohnsumme: '170.000,00' }, [], vorschlag);
        expect(r.werte).toEqual({ jahr: '2025', beitrag: '3.786,00', lohnsumme: '176.900,00' });
        expect(r.gefuellt).toEqual(['jahr', 'beitrag', 'lohnsumme']);
        expect(r.konflikte).toEqual([]);
    });
    it('lässt selbst geänderte Felder stehen und meldet abweichende Werte', () => {
        const r = vorschlagAnwenden({ jahr: '2025', beitrag: '3.700,00', lohnsumme: '176.900,00' }, ['beitrag', 'lohnsumme'], vorschlag);
        expect(r.werte.beitrag).toBe('3.700,00');
        expect(r.konflikte).toEqual(['beitrag']);
        expect(r.gefuellt).toEqual(['jahr']);
    });
    it('überschreibt selbst geleerte Felder', () => {
        const r = vorschlagAnwenden({ jahr: '2025', beitrag: '', lohnsumme: '' }, ['beitrag'], vorschlag);
        expect(r.werte.beitrag).toBe('3.786,00');
        expect(r.konflikte).toEqual([]);
    });
    it('ignoriert fehlende Werte der KI', () => {
        const r = vorschlagAnwenden({ jahr: '2025', beitrag: '', lohnsumme: '' }, [], { ...vorschlag, beitrag: null, lohnsumme: null, jahr: null });
        expect(r.gefuellt).toEqual([]);
    });
});

describe('bescheidGeaendert', () => {
    it('erkennt geänderte Werte oder eine neue PDF', () => {
        expect(bescheidGeaendert(BESCHEID, { jahr: '2025', beitrag: '3.786,00', lohnsumme: '176900' }, null)).toBe(false);
        expect(bescheidGeaendert(BESCHEID, { jahr: '2025', beitrag: '3.800', lohnsumme: '176900' }, null)).toBe(true);
        expect(bescheidGeaendert(BESCHEID, { jahr: '2024', beitrag: '3786', lohnsumme: '176900' }, null)).toBe(true);
        expect(bescheidGeaendert(BESCHEID, { jahr: '2025', beitrag: '3786', lohnsumme: '176900' }, pdf)).toBe(true);
    });
});
