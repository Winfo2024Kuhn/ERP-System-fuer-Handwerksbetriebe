import { describe, expect, it } from 'vitest';
import { beleg } from '../belegTestdaten';
import { kassenstandDanach, kategorieBeimSpeichern, laeuftUeberKasse } from './kassenWirkung';

describe('Wo die Buchung beim Speichern landet', () => {
    it('richtet sich nach der gewählten Zahlungsart, nicht nach der alten Kategorie', () => {
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'KASSE_AUSGABE' }), 'Überweisung')).toBe('BANK');
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'BANK' }), 'Bar')).toBe('KASSE_AUSGABE');
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'KASSE_EINNAHME' }), 'Bar')).toBe('KASSE_EINNAHME');
    });

    it('behält die Kategorie bei Privatem, Umbuchungen und ohne Zahlungsart', () => {
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'PRIVATEINLAGE' }), 'Überweisung')).toBe('PRIVATEINLAGE');
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'KASSE_AUSGABE', istUmbuchung: true }), 'Überweisung')).toBe('KASSE_AUSGABE');
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'KASSE_AUSGABE' }), ' ')).toBe('KASSE_AUSGABE');
    });

    it('selbst angelegte Zahlungsarten sind nie bar', () => {
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'KASSE_AUSGABE' }), 'Gutschein')).toBe('SONSTIGER_BELEG');
        expect(kategorieBeimSpeichern(beleg({ belegKategorie: 'BANK' }), 'Gutschein')).toBe('SONSTIGER_BELEG');
    });

    it.each([['KASSE_AUSGABE', true], ['KASSE_EINNAHME', true], ['PRIVATENTNAHME', true], ['PRIVATEINLAGE', true], ['BANK', false], ['KREDITKARTE', false], ['SONSTIGER_BELEG', false]] as const)(
        '%s über die Kasse: %s', (kategorie, erwartet) => expect(laeuftUeberKasse(kategorie)).toBe(erwartet));
});

describe('Kassenstand nach dem Prüfen', () => {
    it('zieht Ausgaben ab und zählt Einnahmen dazu', () => {
        expect(kassenstandDanach(200, beleg(), 'KASSE_AUSGABE', 50)).toBe(150);
        expect(kassenstandDanach(200, beleg(), 'PRIVATEINLAGE', 50)).toBe(250);
    });

    it('rechnet einen schon geprüften Barbeleg nicht doppelt', () => {
        const alt = beleg({ status: 'VALIDIERT', belegKategorie: 'KASSE_AUSGABE', betragBrutto: 50 });
        expect(kassenstandDanach(150, alt, 'KASSE_AUSGABE', 60)).toBe(140);
    });

    it('zählt den alten Betrag nicht, wenn der Beleg bisher über die Bank lief', () => {
        const alt = beleg({ status: 'VALIDIERT', belegKategorie: 'BANK', betragBrutto: 50 });
        expect(kassenstandDanach(200, alt, 'KASSE_AUSGABE', 50)).toBe(150);
    });
});
