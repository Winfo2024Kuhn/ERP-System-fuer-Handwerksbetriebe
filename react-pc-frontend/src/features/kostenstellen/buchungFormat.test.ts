import { describe, expect, it } from 'vitest';
import { anteilText, buchungenZaehlerText, dateinameAusKopf, quelleText, streckungText, ursprungLink, vorschauArt } from './buchungFormat';
import type { Buchung } from './auswertungApi';

const buchung = (teil: Partial<Buchung>): Buchung => ({
    schluessel: 'LIEFERANT_DOKUMENT-812', quelle: 'LIEFERANT_DOKUMENT', datum: '2026-03-14',
    lieferantId: 5, lieferantName: 'Muster GmbH', nummer: 'RE-4711', beschreibung: 'Reifen',
    betrag: 300, betragImZeitraum: 300, prozent: 100, streckungJahre: null, streckungStartJahr: null,
    dokumentTyp: 'RECHNUNG', dokumentId: 812, belegId: null,
    dateiUrl: '/api/lieferant-dokumente/812/download', dateiName: 'rechnung.pdf', mimeType: 'application/pdf', ...teil,
});

describe('quelleText', () => {
    it('nennt Lieferantenrechnungen und Belege beim Namen', () => {
        expect(quelleText('LIEFERANT_DOKUMENT')).toBe('Lieferantenrechnung');
        expect(quelleText('BELEG_SPLIT')).toBe('Beleg & Kasse');
        expect(quelleText('BELEG_DIREKT')).toBe('Beleg & Kasse');
    });
});

describe('vorschauArt', () => {
    it('erkennt PDFs am Dateityp oder an der Endung', () => {
        expect(vorschauArt(buchung({}))).toBe('pdf');
        expect(vorschauArt(buchung({ mimeType: null, dateiName: 'Scan.PDF' }))).toBe('pdf');
    });

    it('erkennt Bilder am Dateityp oder an der Endung', () => {
        expect(vorschauArt(buchung({ mimeType: 'image/jpeg', dateiName: 'kassenzettel.jpg' }))).toBe('bild');
        expect(vorschauArt(buchung({ mimeType: null, dateiName: 'kassenzettel.PNG' }))).toBe('bild');
    });

    it('zeigt andere Dateien im Dokumentfenster ohne PDF-Anzeige', () => {
        expect(vorschauArt(buchung({ mimeType: 'application/zip', dateiName: 'paket.zip' }))).toBe('datei');
        expect(vorschauArt(buchung({ mimeType: null, dateiName: null }))).toBe('pdf');
    });

    it('liefert ohne Datei nichts', () => {
        expect(vorschauArt(buchung({ dateiUrl: null }))).toBeNull();
    });
});

describe('streckungText', () => {
    it('beschreibt die Verteilung über mehrere Jahre mit dem Rechnungsbetrag', () => {
        expect(streckungText(buchung({ streckungJahre: 3, streckungStartJahr: 2025, betrag: 300, betragImZeitraum: 100 })))
            .toBe('verteilt über 3 Jahre (2025–2027), Rechnung 300,00 €');
    });

    it('kommt ohne Startjahr aus', () => {
        expect(streckungText(buchung({ streckungJahre: 2, streckungStartJahr: null })))
            .toBe('verteilt über 2 Jahre, Rechnung 300,00 €');
    });

    it('liefert nichts, wenn nicht verteilt wurde', () => {
        expect(streckungText(buchung({}))).toBeNull();
        expect(streckungText(buchung({ streckungJahre: 1, streckungStartJahr: 2026 }))).toBeNull();
    });
});

describe('anteilText', () => {
    it('zeigt den Anteil nur unter 100 %', () => {
        expect(anteilText(50)).toBe('50 %');
        expect(anteilText(33.3)).toBe('33,3 %');
        expect(anteilText(100)).toBeNull();
    });

    it('nennt einen festen Betrag beim Namen', () => {
        expect(anteilText(null)).toBe('fester Betrag');
    });
});

describe('ursprungLink', () => {
    it('führt bei Lieferantenrechnungen zum Lieferanten, Reiter Dokumente', () => {
        expect(ursprungLink(buchung({}))).toEqual({ adresse: '/lieferanten?lieferantId=5&tab=dokumente', text: 'Zum Lieferanten' });
    });

    it('führt bei Belegen zu „Belege & Kasse“', () => {
        expect(ursprungLink(buchung({ quelle: 'BELEG_DIREKT', belegId: 77, lieferantId: null })))
            .toEqual({ adresse: '/belege-kasse?belegId=77', text: 'Zum Beleg' });
    });

    it('liefert nichts, wenn die Herkunft keine Adresse hat', () => {
        expect(ursprungLink(buchung({ lieferantId: null }))).toBeNull();
        expect(ursprungLink(buchung({ quelle: 'BELEG_SPLIT', belegId: null }))).toBeNull();
    });
});

describe('buchungenZaehlerText', () => {
    it('nennt Anzahl und Summe', () => {
        expect(buchungenZaehlerText(140, 12345.67)).toBe('140 Buchungen · 12.345,67 €');
        expect(buchungenZaehlerText(1, 5)).toBe('1 Buchung · 5,00 €');
    });
});

describe('dateinameAusKopf', () => {
    it('liest den Namen aus Content-Disposition', () => {
        expect(dateinameAusKopf('attachment; filename="Kostenstelle-Fuhrpark-2026.csv"', 'x.csv')).toBe('Kostenstelle-Fuhrpark-2026.csv');
        expect(dateinameAusKopf("attachment; filename*=UTF-8''Kostenstelle-B%C3%BCro-alle.csv", 'x.csv')).toBe('Kostenstelle-Büro-alle.csv');
    });

    it('nimmt den Ersatznamen, wenn der Kopf fehlt oder kaputt ist', () => {
        expect(dateinameAusKopf(null, 'x.csv')).toBe('x.csv');
        expect(dateinameAusKopf('attachment', 'x.csv')).toBe('x.csv');
        expect(dateinameAusKopf("attachment; filename*=UTF-8''%E0%A4%A", 'x.csv')).toBe('x.csv');
    });
});
