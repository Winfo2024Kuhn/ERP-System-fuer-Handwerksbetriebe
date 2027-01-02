import { describe, expect, it } from 'vitest';
import { eintrag } from './hochladenTestdaten';
import { gespeichertText, offeneFrage, teilDatei } from './sammelPdf';

const ganze = new File(['%PDF-ganz'], 'sammel.pdf', { type: 'application/pdf' });

describe('teilDatei', () => {
    it('nimmt nur die Seiten dieser Rechnung und benennt sie nach der Nummer', () => {
        const teil = teilDatei(ganze, eintrag({ dokumentNummer: 'RE/1' }, btoa('%PDF-teil'), '3-4'));
        expect(teil).toMatchObject({ ganzeDatei: false });
        expect(teil.datei).toMatchObject({ name: 'RE_1_seiten_3-4.pdf', type: 'application/pdf', size: 9 });
        expect(teilDatei(ganze, eintrag({ dokumentNummer: null }, btoa('x'), '5')).datei.name).toBe('rechnung_seiten_5.pdf');
    });

    it('ohne oder mit kaputten Einzelseiten bleibt die ganze Datei, und das ist vermerkt', () => {
        expect(teilDatei(ganze, eintrag())).toEqual({ datei: ganze, ganzeDatei: true });
        expect(teilDatei(ganze, eintrag({}, '%%%'))).toEqual({ datei: ganze, ganzeDatei: true });
    });
});

describe('gespeichertText', () => {
    it('zählt gespeicherte und übersprungene Rechnungen', () => {
        expect(gespeichertText({ gespeichert: 3, uebersprungen: 1, offen: 0 })).toBe('3 Rechnungen gespeichert, 1 übersprungen.');
        expect(gespeichertText({ gespeichert: 1, uebersprungen: 0, offen: 0 })).toBe('1 Rechnung gespeichert.');
        expect(gespeichertText({ gespeichert: 0, uebersprungen: 2, offen: 0 })).toBe('Keine Rechnung gespeichert, 2 übersprungen.');
        expect(gespeichertText({ gespeichert: 2, uebersprungen: 0, offen: 3 }, true)).toBe('2 Rechnungen gespeichert und zugeordnet, 3 nicht gespeichert.');
    });
});

it('die Rückfrage nennt die Zahl der offenen Rechnungen', () => {
    expect(offeneFrage(2, 1).message).toBe('2 Rechnungen aus dieser Datei sind noch nicht gespeichert. Eine ist schon gespeichert und bleibt.');
    expect(offeneFrage(1, 3).message).toBe('1 Rechnung aus dieser Datei ist noch nicht gespeichert. 3 sind schon gespeichert und bleiben.');
    expect(offeneFrage(3, 0).message).toBe('3 Rechnungen aus dieser Datei sind noch nicht gespeichert.');
});
