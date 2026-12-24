import { describe, expect, it } from 'vitest';
import { alleThemen } from '../../../themen/themen';
import { telefonThemen } from './telefonThemen';

const stand = (daten: Parameters<typeof telefonThemen>[0]) => alleThemen(telefonThemen(daten)).map(t => [t.id, t.stand]);

describe('telefonThemen', () => {
    it('zeigt den Stand je Thema', () => {
        expect(stand({ einstellungen: { aktiv: true, letzterFehler: null }, telefon: 'LAN: PC Büro', telefonbuch: { aktiv: true, anzahlEintraege: 42 } })).toEqual([
            ['fritzbox', 'eingeschaltet'], ['rechner', 'LAN: PC Büro'], ['telefonbuch', '42 Einträge'], ['abrufen', undefined],
        ]);
        expect(stand({ einstellungen: { aktiv: false, letzterFehler: 'x' }, telefon: null, telefonbuch: { aktiv: false, anzahlEintraege: 0 } })).toEqual([
            ['fritzbox', 'ausgeschaltet'], ['rechner', 'noch keins ausgewählt'], ['telefonbuch', 'wird nicht übertragen'], ['abrufen', undefined],
        ]);
        expect(stand({ einstellungen: { aktiv: true, letzterFehler: 'Zeit überschritten' }, telefon: null, telefonbuch: { aktiv: true, anzahlEintraege: 1 } })
            .map(([, text]) => text)).toEqual(['letzter Abruf mit Fehler', 'noch keins ausgewählt', '1 Eintrag', undefined]);
    });

    it('lässt fehlende Angaben weg', () => {
        expect(stand({ einstellungen: null, telefon: null, telefonbuch: null })[0]).toEqual(['fritzbox', undefined]);
    });
});
