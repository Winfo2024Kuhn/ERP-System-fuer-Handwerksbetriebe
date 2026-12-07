import { describe, expect, it } from 'vitest';
import {
    MAX_PDF_BYTES, bruttolohnEntwurf, bruttolohnFuerApi, jahrOptionenNachtrag, monatOptionenNachtrag, nachtragVollstaendig,
    pruefeBruttolohn, pruefePdf, vormonat,
} from './lohnNachtragen';

const HEUTE = new Date(2026, 2, 15); // 15.03.2026

const pdf = (name: string, groesse = 1000, typ = 'application/pdf') => {
    const datei = new File(['x'], name, { type: typ });
    Object.defineProperty(datei, 'size', { value: groesse });
    return datei;
};

describe('vormonat', () => {
    it('liefert den Monat davor', () => {
        expect(vormonat(HEUTE)).toEqual({ jahr: 2026, monat: 2 });
    });
    it('springt im Januar ins Vorjahr', () => {
        expect(vormonat(new Date(2026, 0, 10))).toEqual({ jahr: 2025, monat: 12 });
    });
});

describe('monatOptionenNachtrag', () => {
    it('sperrt künftige Monate im laufenden Jahr', () => {
        const optionen = monatOptionenNachtrag(2026, HEUTE);
        expect(optionen).toHaveLength(12);
        expect(optionen[2]).toEqual({ value: '3', label: 'März' });
        expect(optionen[3]).toEqual({ value: '4', label: 'April', disabled: true });
    });
    it('lässt im Vorjahr alle Monate zu', () => {
        expect(monatOptionenNachtrag(2025, HEUTE).some(o => o.disabled)).toBe(false);
    });
});

describe('jahrOptionenNachtrag', () => {
    it('bietet das laufende Jahr und fünf Vorjahre, neuestes zuerst', () => {
        expect(jahrOptionenNachtrag(HEUTE).map(o => o.value)).toEqual(['2026', '2025', '2024', '2023', '2022', '2021']);
    });
});

describe('pruefeBruttolohn', () => {
    it('liest das deutsche Format mit Tausenderpunkt', () => {
        expect(pruefeBruttolohn('2.879,80')).toEqual({ ok: true, wert: 2879.8 });
        expect(pruefeBruttolohn(' 3000 ')).toEqual({ ok: true, wert: 3000 });
    });
    it('verlangt einen Betrag', () => {
        expect(pruefeBruttolohn('')).toEqual({ ok: false, meldung: 'Bitte den Bruttolohn eintragen.' });
        expect(pruefeBruttolohn('abc')).toEqual({ ok: false, meldung: 'Bitte den Bruttolohn als Betrag eingeben, z. B. 2.879,80.' });
    });
    it('lehnt 0, negative Beträge und mehr als zwei Nachkommastellen ab', () => {
        expect(pruefeBruttolohn('0')).toEqual({ ok: false, meldung: 'Der Bruttolohn muss über 0 € liegen.' });
        expect(pruefeBruttolohn('-5')).toEqual({ ok: false, meldung: 'Der Bruttolohn muss über 0 € liegen.' });
        expect(pruefeBruttolohn('12,345')).toEqual({ ok: false, meldung: 'Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eingeben.' });
    });
});

describe('bruttolohnFuerApi', () => {
    it('schreibt den Betrag mit Punkt und zwei Nachkommastellen', () => {
        expect(bruttolohnFuerApi(2879.8)).toBe('2879.80');
    });
});

describe('pruefePdf', () => {
    it('nimmt eine PDF bis 20 MB an (Sammel-PDF aller Mitarbeiter)', () => {
        expect(MAX_PDF_BYTES).toBe(20 * 1024 * 1024);
        expect(pruefePdf(pdf('lohn.PDF', MAX_PDF_BYTES))).toBeNull();
    });
    it('lehnt andere Dateien und zu große ab', () => {
        expect(pruefePdf(pdf('lohn.jpg', 1000, 'image/jpeg'))).toBe('Bitte eine PDF-Datei auswählen.');
        expect(pruefePdf(pdf('lohn.pdf', MAX_PDF_BYTES + 1))).toBe('Die Datei ist zu groß (höchstens 20 MB).');
    });
});

describe('nachtragVollstaendig', () => {
    const voll = { mitarbeiterId: '4', jahr: '2026', monat: '2', bruttolohn: '2.879,80' };
    it('ist erst mit Mitarbeiter, Monat, Jahr und Bruttolohn vollständig', () => {
        expect(nachtragVollstaendig(voll)).toBe(true);
        expect(nachtragVollstaendig({ ...voll, mitarbeiterId: '' })).toBe(false);
        expect(nachtragVollstaendig({ ...voll, monat: '' })).toBe(false);
        expect(nachtragVollstaendig({ ...voll, bruttolohn: '  ' })).toBe(false);
    });
});

describe('bruttolohnEntwurf', () => {
    it('zeigt einen gespeicherten Betrag im deutschen Format zum Bearbeiten', () => {
        expect(bruttolohnEntwurf(2879.8)).toBe('2.879,80');
        expect(bruttolohnEntwurf(100)).toBe('100,00');
    });
    it('lässt das Feld leer, wenn kein Betrag gespeichert ist', () => {
        expect(bruttolohnEntwurf(null)).toBe('');
    });
});
