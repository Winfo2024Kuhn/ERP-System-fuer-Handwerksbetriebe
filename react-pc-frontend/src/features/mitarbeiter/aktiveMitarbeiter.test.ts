import { describe, expect, it } from 'vitest';
import { aktiveMitarbeiterAuswahl, ausgeschiedeneMitarbeiterAuswahl } from './aktiveMitarbeiter';

describe('aktiveMitarbeiterAuswahl', () => {
    it('nimmt nur aktive Mitarbeiter, sortiert nach Nachname, mit Monatslohn', () => {
        expect(aktiveMitarbeiterAuswahl([
            { id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true, monatslohnAktuell: null },
            { id: 2, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true, monatslohnAktuell: 603 },
            { id: 3, vorname: 'Otto', nachname: 'Beispiel', aktiv: false, monatslohnAktuell: 1000 },
            { id: 4, vorname: 'Anna', nachname: 'Alt', aktiv: true },
        ])).toEqual([
            { id: 4, name: 'Anna Alt', monatslohnAktuell: null },
            { id: 2, name: 'Erika Musterfrau', monatslohnAktuell: 603 },
            { id: 1, name: 'Max Mustermann', monatslohnAktuell: null },
        ]);
    });

    it('verträgt eine kaputte Antwort', () => {
        expect(aktiveMitarbeiterAuswahl(null)).toEqual([]);
    });

    it('liefert die ausgeschiedenen getrennt, ebenfalls nach Nachname', () => {
        expect(ausgeschiedeneMitarbeiterAuswahl([
            { id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
            { id: 2, vorname: 'Moritz', nachname: 'Muster', aktiv: false },
            { id: 3, vorname: 'Erika', nachname: 'Alt', aktiv: false },
        ]).map(m => m.name)).toEqual(['Erika Alt', 'Moritz Muster']);
        expect(ausgeschiedeneMitarbeiterAuswahl(null)).toEqual([]);
    });
});
