import { describe, expect, it } from 'vitest';
import {
    ALLE_ARTIKEL, baueAufschlagBaum, pruefeAufschlag, startAufgeklappt, sucheOrdner, verkaufspreis, vorfahrenVon, werteAus,
    type AufschlagUebersicht, type Eingaben,
} from './aufschlagRechnung';

/** Betriebsstoffe › Reinigungsmittel › Korrosionsschutz, Betriebsstoffe › Gase, Elektrik. Nur Dummy-Daten. */
const daten = (allgemein: number | null = null, prozente: Record<number, number> = {}): AufschlagUebersicht => ({
    allgemein,
    kategorien: [
        { id: 1, oberkategorieId: null, name: 'Betriebsstoffe', prozent: prozente[1] ?? null },
        { id: 2, oberkategorieId: 1, name: 'Reinigungsmittel', prozent: prozente[2] ?? null },
        { id: 3, oberkategorieId: 2, name: 'Korrosionsschutz', prozent: prozente[3] ?? null },
        { id: 4, oberkategorieId: 1, name: 'Gase', prozent: prozente[4] ?? null },
        { id: 5, oberkategorieId: null, name: 'Elektrik', prozent: prozente[5] ?? null },
    ],
});
const auswerten = (d: AufschlagUebersicht, eingaben: Eingaben = {}) => werteAus(d.allgemein, baueAufschlagBaum(d.kategorien), eingaben);

describe('pruefeAufschlag', () => {
    it.each([
        ['', null], ['  ', null], ['0', 0], ['20', 20], ['12,5', 12.5], ['999,99', 999.99], [' 7 ', 7],
        ['12,', 12], // mitten im Tippen von „12,5“
    ])('nimmt „%s“ an', (text, wert) => {
        expect(pruefeAufschlag(text)).toEqual({ gueltig: true, wert });
    });

    it.each(['-1', '1000', '999,991', 'abc', '12.5', '1,2,3', ','])('lehnt „%s“ mit Hinweis ab', (text) => {
        expect(pruefeAufschlag(text)).toEqual({ gueltig: false, hinweis: 'Trag eine Zahl von 0 bis 999,99 ein.' });
    });

    it('nimmt höchstens zwei Stellen nach dem Komma, sonst würde beim Speichern still gerundet', () => {
        expect(pruefeAufschlag('12,345')).toEqual({ gueltig: false, hinweis: 'Höchstens zwei Stellen nach dem Komma.' });
        expect(pruefeAufschlag('12,340')).toEqual({ gueltig: true, wert: 12.34 });
    });
});

describe('verkaufspreis', () => {
    it('macht aus 100 € Einkauf den Verkaufspreis auf den Cent', () => {
        expect([0, 20, 12.35, 999.99].map(verkaufspreis)).toEqual([100, 120, 112.35, 1099.99]);
    });
});

describe('werteAus: welcher Aufschlag gilt', () => {
    it('eigener Wert, sonst nächster Ordner darüber mit Wert, sonst Alle Artikel', () => {
        const { zeilen } = auswerten(daten(10, { 1: 20 }));
        expect(zeilen.get(ALLE_ARTIKEL)).toMatchObject({ art: 'eigen', prozent: 10, text: '10' });
        expect(zeilen.get(1)).toMatchObject({ art: 'eigen', prozent: 20 });
        expect(zeilen.get(3)).toMatchObject({ art: 'geerbt', prozent: 20, von: 'Betriebsstoffe', text: '' });
        expect(zeilen.get(5)).toMatchObject({ art: 'geerbt', prozent: 10, von: 'Alle Artikel' });
    });

    it('rechnet mit ungespeicherten Eingaben; der nächste Ordner darüber gewinnt', () => {
        const { zeilen } = auswerten(daten(null, { 1: 20 }), { 2: '30', 5: '35' });
        expect(zeilen.get(2)).toMatchObject({ art: 'eigen', prozent: 30, text: '30', geaendert: true });
        expect(zeilen.get(3)).toMatchObject({ art: 'geerbt', prozent: 30, von: 'Reinigungsmittel', geaendert: false });
        expect(zeilen.get(4)).toMatchObject({ prozent: 20, von: 'Betriebsstoffe' });
        expect(zeilen.get(5)).toMatchObject({ prozent: 35 });
    });

    it('0 ist ein eigener Wert, leer heißt nicht eingestellt', () => {
        const { zeilen } = auswerten(daten(10, { 1: 20 }), { 2: '0', 1: '' });
        expect(zeilen.get(2)).toMatchObject({ art: 'eigen', prozent: 0 });
        expect(zeilen.get(3)).toMatchObject({ art: 'geerbt', prozent: 0, von: 'Reinigungsmittel' });
        expect(zeilen.get(1)).toMatchObject({ art: 'geerbt', prozent: 10, von: 'Alle Artikel' });
    });

    it('nirgends etwas eingestellt: kein Aufschlag', () => {
        const { zeilen } = auswerten(daten());
        expect(zeilen.get(ALLE_ARTIKEL)).toMatchObject({ art: 'keiner', prozent: null });
        expect(zeilen.get(3)).toMatchObject({ art: 'keiner', prozent: null, von: null });
    });

    it('ungültige Eingabe: Hinweis an der Zeile, darunter bleibt der Preis offen statt falsch', () => {
        const { zeilen, ungueltig } = auswerten(daten(10), { 1: '1000' });
        expect(zeilen.get(1)).toMatchObject({ art: 'ungueltig', hinweis: 'Trag eine Zahl von 0 bis 999,99 ein.' });
        expect(zeilen.get(2)).toMatchObject({ art: 'offen', von: 'Betriebsstoffe', prozent: null });
        expect(zeilen.get(5)).toMatchObject({ art: 'geerbt', prozent: 10 });
        expect(ungueltig).toEqual([1]);
    });

    it('übersteht Kreise, Selbstbezug und fehlende Oberordner, ohne Ordner zu verlieren', () => {
        const { zeilen } = auswerten({
            allgemein: 5,
            kategorien: [
                { id: 1, oberkategorieId: 2, name: 'A', prozent: null },
                { id: 2, oberkategorieId: 1, name: 'B', prozent: 8 },
                { id: 3, oberkategorieId: 3, name: 'Selbst', prozent: null },
                { id: 4, oberkategorieId: 99, name: 'Verwaist', prozent: null },
            ],
        });
        expect(zeilen.get(1)).toMatchObject({ prozent: 8, von: 'B' });
        expect(zeilen.get(3)).toMatchObject({ prozent: 5, von: 'Alle Artikel' });
        expect(zeilen.get(4)).toMatchObject({ prozent: 5 });
    });
});

describe('werteAus: was gespeichert wird', () => {
    it('schickt nur geänderte Zeilen; „Alle Artikel“ nur, wenn geändert', () => {
        expect(auswerten(daten(10, { 1: 20 }), { 1: '25', 5: '35' }).auftrag).toEqual({
            kategorien: [{ id: 1, prozent: 25 }, { id: 5, prozent: 35 }],
        });
        expect(auswerten(daten(10), { [ALLE_ARTIKEL]: '15,5' }).auftrag).toEqual({ allgemein: { prozent: 15.5 }, kategorien: [] });
    });

    it('Leeren schickt null; anders geschriebene gleiche Zahlen sind keine Änderung', () => {
        const { auftrag, geaendert } = auswerten(daten(10, { 1: 20, 5: 35 }), { [ALLE_ARTIKEL]: '', 1: '20,0', 5: '' });
        expect(auftrag).toEqual({ allgemein: { prozent: null }, kategorien: [{ id: 5, prozent: null }] });
        expect(geaendert).toEqual([ALLE_ARTIKEL, 5]);
    });

    it('zählt ungültige Eingaben als Änderung, gibt sie aber nicht zum Speichern frei', () => {
        const { geaendert, auftrag } = auswerten(daten(), { 5: 'abc', 2: '7' });
        expect(geaendert).toEqual([2, 5]);
        expect(auftrag.kategorien).toEqual([{ id: 2, prozent: 7 }]);
    });
});

describe('werteAus: eigene Aufschläge in Unterordnern', () => {
    it('zählt sie je Ordner in jeder Tiefe, auch ungespeicherte, ohne den Ordner selbst', () => {
        const { zeilen } = auswerten(daten(null, { 1: 20, 3: 40 }), { 4: '5' });
        expect(zeilen.get(1)?.eigeneDarunter).toBe(2);
        expect(zeilen.get(2)?.eigeneDarunter).toBe(1);
        expect(zeilen.get(3)?.eigeneDarunter).toBe(0);
    });
});

describe('Baum: Aufklappen und Suchen', () => {
    it('klappt beim Öffnen nur die Ordner über einem eigenen Aufschlag auf', () => {
        expect(startAufgeklappt(baueAufschlagBaum(daten(10).kategorien))).toEqual(new Set());
        expect(startAufgeklappt(baueAufschlagBaum(daten(null, { 3: 40, 5: 1 }).kategorien))).toEqual(new Set([1, 2]));
    });

    it('nennt die Ordner über einem Ordner', () => {
        const baum = baueAufschlagBaum(daten().kategorien);
        expect(vorfahrenVon(baum, [3])).toEqual(new Set([1, 2]));
        expect(vorfahrenVon(baum, [ALLE_ARTIKEL, 1])).toEqual(new Set());
    });

    it('findet Ordner nach Name samt Oberordnern; Unterordner der Treffer bleiben aufklappbar', () => {
        const baum = baueAufschlagBaum(daten().kategorien);
        expect(sucheOrdner(baum, ' REINIG')).toEqual({ sichtbar: new Set([1, 2, 3]), aufgeklappt: new Set([1]) });
        expect(sucheOrdner(baum, 'xyz').sichtbar.size).toBe(0);
        expect(sucheOrdner(baum, 'gase').sichtbar).toEqual(new Set([1, 4]));
    });
});
