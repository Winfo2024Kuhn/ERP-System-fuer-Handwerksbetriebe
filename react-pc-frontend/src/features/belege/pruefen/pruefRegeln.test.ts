import { describe, expect, it } from 'vitest';
import { heuteIso } from '../../../lib/datum';
import { beleg } from '../belegTestdaten';
import { belegartOptionen, belegartVon, geaenderteBelegart, uebernahmeMeldung, zahlungsFelder, zahlungsRegel } from './pruefRegeln';

describe('Art des Belegs', () => {
    it('bietet genau die sechs Arten in Alltagssprache an', () => {
        expect(belegartOptionen('RECHNUNG').map(o => o.label)).toEqual([
            'Rechnung', 'Gutschrift', 'Lieferschein', 'Angebot', 'Auftragsbestätigung', 'Kassenbon oder Sonstiges',
        ]);
    });

    it('behält ein erkanntes Werkstoffzeugnis als eigene Auswahl', () => {
        expect(belegartVon('WERKSTOFFZEUGNIS')).toBe('WERKSTOFFZEUGNIS');
        expect(belegartOptionen('WERKSTOFFZEUGNIS').at(-1)).toEqual({ value: 'WERKSTOFFZEUGNIS', label: 'Werkstoffzeugnis' });
    });

    it.each([[null], [undefined], ['BELEG'], ['SONSTIG'], ['UNBEKANNT']])('zeigt %s als „Kassenbon oder Sonstiges“', (typ) => {
        expect(belegartVon(typ)).toBe('SONSTIG');
    });

    it('nennt die Art nur, wenn sie wirklich geändert wurde', () => {
        expect(geaenderteBelegart(null, 'RECHNUNG')).toBeUndefined();
        expect(geaenderteBelegart('RECHNUNG', 'RECHNUNG')).toBeUndefined();
        expect(geaenderteBelegart('SONSTIG', null)).toBeUndefined();
        expect(geaenderteBelegart('LIEFERSCHEIN', 'RECHNUNG')).toBe('LIEFERSCHEIN');
    });
});

describe('Muss nach der Zahlung gefragt werden?', () => {
    it('macht einen Kassenbon mit Lieferant zur Rechnung, ohne Lieferant nicht', () => {
        expect(zahlungsRegel(beleg(), 'SONSTIG', 'Überweisung', 8)).toBe('FRAGE');
        expect(zahlungsRegel(beleg(), 'SONSTIG', 'Überweisung', null)).toBe('KEINE');
        expect(zahlungsRegel(beleg(), 'SONSTIG', 'Überweisung', 0)).toBe('KEINE');
        expect(zahlungsRegel(beleg(), 'SONSTIG', 'Rechnung', null)).toBe('FRAGE');
    });

    it('kennt sofort Bezahltes und Arten, die niemand bezahlt', () => {
        expect(zahlungsRegel(beleg(), 'RECHNUNG', 'Überweisung', 8)).toBe('FRAGE');
        expect(zahlungsRegel(beleg(), 'SONSTIG', 'Bar', null)).toBe('SOFORT');
        expect(zahlungsRegel(beleg(), 'LIEFERSCHEIN', 'Bar', 8)).toBe('KEINE');
        expect(zahlungsRegel(beleg(), 'ANGEBOT', 'Rechnung', 8)).toBe('KEINE');
    });

    it.each([{ belegKategorie: 'PRIVATEINLAGE' }, { belegKategorie: 'PRIVATENTNAHME' }, { istUmbuchung: true }] as const)('lässt %o ganz außen vor', (teil) => {
        for (const zahlungsart of ['Bar', 'Überweisung', 'Rechnung']) expect(zahlungsRegel(beleg(teil), 'RECHNUNG', zahlungsart, 8)).toBe('KEINE');
    });
});

describe('Zahlungsstand im Request', () => {
    const wahl = { bezahlt: false, bezahltAm: '2026-09-08' };

    it('sendet die Auswahl, die der Nutzer sieht', () => {
        expect(zahlungsFelder('FRAGE', wahl, '2026-09-01')).toEqual({ zahlungsstatus: 'OFFEN', bezahltAm: null });
        expect(zahlungsFelder('FRAGE', { ...wahl, bezahlt: true }, '2026-09-01')).toEqual({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-09-08' });
    });

    it('nimmt bei Bar und EC-Karte das Belegdatum, nur ohne Belegdatum heute', () => {
        expect(zahlungsFelder('SOFORT', wahl, '2026-09-01')).toEqual({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-09-01' });
        expect(zahlungsFelder('SOFORT', wahl, '')).toEqual({ zahlungsstatus: 'BEZAHLT', bezahltAm: heuteIso() });
    });

    it('sendet nichts, wenn es nichts zu bezahlen gibt', () => {
        expect(zahlungsFelder('KEINE', wahl, '2026-09-01')).toEqual({});
    });
});

describe('Meldung nach dem Speichern', () => {
    const doppelt = 'Beleg gespeichert. Diese Rechnung gibt es bei dem Lieferanten schon, sie wurde nicht noch einmal angelegt.';

    it.each([
        ['OFFENE_POSTEN', 'success', 'Beleg gespeichert. Die Rechnung steht jetzt in Offene Posten.'],
        ['BESTELLUNGEN', 'success', 'Beleg gespeichert. Du findest ihn jetzt in Bestellungen.'],
        ['SCHON_VORHANDEN', 'warning', doppelt],
        ['UNVERAENDERT', 'warning', 'Beleg gespeichert. Die Rechnung ist schon genehmigt oder bezahlt. Betrag, Datum und Nummer bleiben dort, wie sie sind.'],
        [null, 'success', 'Beleg gespeichert.'],
        [undefined, 'success', 'Beleg gespeichert.'],
    ] as const)('%s', (uebernahme, art, text) => {
        expect(uebernahmeMeldung(uebernahme, false)).toEqual({ art, text });
    });

    it('schickt bei einer doppelten, schon bezahlten Rechnung zum Nachsehen in die Offenen Posten', () => {
        expect(uebernahmeMeldung('SCHON_VORHANDEN', true).text).toBe(`${doppelt} Prüf in Offene Posten, ob sie dort schon als bezahlt steht.`);
        expect(uebernahmeMeldung('OFFENE_POSTEN', true).text).not.toContain('Prüf in');
    });
});
