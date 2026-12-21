import { describe, expect, it } from 'vitest';
import {
    ausfuehrungsGrenzen,
    downloadSperrgrund,
    entwuerfeNachVorschau,
    pruefeSammel,
    type SammelVorschau,
    type VorschauPosten,
} from './sammelRechnung';

const posten = (id: number, teil: Partial<VorschauPosten> = {}): VorschauPosten => ({
    id, lieferantName: 'Muster GmbH', dokumentNummer: `RE-${id}`, betrag: 100, betragBrutto: 100,
    skontoBetrag: null, skontoProzent: null, skontoFrist: null, mitSkonto: false,
    iban: 'DE02120300000000202051', kontoinhaber: 'Muster GmbH', verwendungszweck: `RE-${id}`, sperrgrund: null, ...teil,
});

describe('entwuerfeNachVorschau', () => {
    it('belegt neue Posten mit dem Betrag vor und lässt eigene Eingaben stehen', () => {
        const bisher = { 1: { text: '90,00', eigen: true }, 2: { text: '100,00', eigen: false } };
        const neu = entwuerfeNachVorschau([posten(1, { betrag: 98 }), posten(2, { betrag: 98 }), posten(3, { betrag: 50.5 })], bisher);
        expect(neu).toEqual({
            1: { text: '90,00', eigen: true },
            2: { text: '98,00', eigen: false },
            3: { text: '50,50', eigen: false },
        });
    });
    it('übergeht gesperrte Posten', () => {
        expect(entwuerfeNachVorschau([posten(1, { sperrgrund: 'Schon bezahlt' })], {})).toEqual({});
    });
});

describe('pruefeSammel', () => {
    it('sammelt die Beträge der überweisbaren Posten und rechnet die Summe', () => {
        const ergebnis = pruefeSammel(
            [posten(1), posten(2), posten(3, { sperrgrund: 'Noch nicht genehmigt' })],
            { 1: { text: '98,50', eigen: true }, 2: { text: '100,00', eigen: false } },
        );
        expect(ergebnis).toEqual({ fehler: {}, posten: [{ id: 1, betrag: 98.5 }, { id: 2, betrag: 100 }], summe: 198.5, anzahl: 2 });
    });
    it('meldet leere oder falsche Beträge je Posten und zählt sie nicht mit', () => {
        const ergebnis = pruefeSammel([posten(1), posten(2)], { 1: { text: '', eigen: true }, 2: { text: '20', eigen: true } });
        expect(ergebnis.fehler).toEqual({ 1: 'Bitte gib einen Betrag über 0 € ein.' });
        expect(ergebnis.summe).toBe(20);
        expect(ergebnis.anzahl).toBe(2);
    });
});

describe('downloadSperrgrund', () => {
    const vorschau: SammelVorschau = {
        posten: [posten(1)], anzahl: 1, summe: 100, auftraggeberName: 'Mustermann Metallbau',
        auftraggeberIban: 'DE02120300000000202051', auftraggeberFehler: null,
    };
    const frei = { vorschau, veraltet: false, fehlerAnzahl: 0, anzahl: 1 };
    it('gibt frei, wenn alles stimmt', () => {
        expect(downloadSperrgrund(frei)).toBeNull();
    });
    it('nennt den Grund in fester Reihenfolge', () => {
        expect(downloadSperrgrund({ ...frei, vorschau: null })).toBe('Die Übersicht wird geladen …');
        expect(downloadSperrgrund({ ...frei, veraltet: true })).toBe('Die Übersicht wird für das neue Datum geladen …');
        expect(downloadSperrgrund({ ...frei, vorschau: { ...vorschau, auftraggeberFehler: 'In den Firmendaten fehlt die eigene IBAN.' } }))
            .toBe('In den Firmendaten fehlt die eigene IBAN.');
        expect(downloadSperrgrund({ ...frei, anzahl: 0 })).toBe('Keine der ausgewählten Rechnungen kann überwiesen werden.');
        expect(downloadSperrgrund({ ...frei, fehlerAnzahl: 1 })).toBe('Bitte gib für jede Rechnung einen Betrag über 0 € ein.');
    });
});

describe('ausfuehrungsGrenzen', () => {
    it('erlaubt heute bis in 90 Tagen', () => {
        expect(ausfuehrungsGrenzen(new Date(2026, 11, 20))).toEqual({ min: '2026-12-20', max: '2027-03-20' });
    });
});
