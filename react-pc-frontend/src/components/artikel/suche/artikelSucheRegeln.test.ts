import { describe, expect, it } from 'vitest';
import type { Artikel } from '../../../types';
import {
    LEERE_FILTER,
    einheitText,
    filterAusUrl,
    formatKg,
    listenAbfrage,
    statusText,
    urlAusFilter,
    zeilenBeschriftungText,
} from './artikelSucheRegeln';

// DSGVO: ausschliesslich Dummy-Daten in Tests.
const artikel = { id: 7, produktname: 'T-Stahl' } as Artikel;

describe('filterAusUrl', () => {
    it('liest alle Filter aus der Adresse', () => {
        const filter = filterAusUrl(new URLSearchParams(
            'q=Rohr&lieferant=Muster%20GmbH&produktlinie=P&werkstoff=S235&kategorieId=4&kategorieName=Rohre'
            + '&herstellverfahren=GESCHWEISST&fertigungszustand=KALT&verzinkbar=true&pulverbeschichtbar=true',
        ));
        expect(filter).toEqual({
            q: 'Rohr', lieferant: 'Muster GmbH', produktlinie: 'P', werkstoff: 'S235',
            kategorieId: 4, kategorieName: 'Rohre', herstellverfahren: 'GESCHWEISST',
            fertigungszustand: 'KALT', verzinkbar: 'true', pulverbeschichtbar: 'true',
        });
    });

    it('faellt bei fehlenden oder kaputten Werten auf die Ausgangslage zurueck', () => {
        expect(filterAusUrl(new URLSearchParams('kategorieId=abc'))).toEqual(LEERE_FILTER);
    });
});

describe('urlAusFilter', () => {
    it('laesst Standardwerte weg', () => {
        expect(urlAusFilter(LEERE_FILTER, 0, 'produktname', 'asc').toString()).toBe('');
    });

    it('schreibt belegte Filter, Seite und abweichende Sortierung', () => {
        const url = urlAusFilter({ ...LEERE_FILTER, q: 'Rohr', kategorieId: 4 }, 2, 'preis', 'desc');
        expect(url.toString()).toBe('q=Rohr&kategorieId=4&page=2&sort=preis&dir=desc');
    });
});

describe('listenAbfrage', () => {
    it('setzt Seite, Groesse, Sortierung und nur belegte Filter', () => {
        const abfrage = listenAbfrage({
            filter: { ...LEERE_FILTER, werkstoff: 'S235', verzinkbar: 'true' },
            seite: 1, groesse: 20, sortierung: 'preis', richtung: 'desc', nurMitLieferantenpreis: false,
        });
        expect(abfrage.toString()).toBe('page=1&size=20&sort=preis&dir=desc&werkstoff=S235&verzinkbar=true');
    });

    it('grenzt auf Artikel mit Lieferantenpreis ein, wenn gefordert', () => {
        const abfrage = listenAbfrage({
            filter: { ...LEERE_FILTER, kategorieId: 3, kategorieName: 'Rohre' },
            seite: 0, groesse: 12, sortierung: 'produktname', richtung: 'asc', nurMitLieferantenpreis: true,
        });
        expect(abfrage.get('nurMitLieferantenpreis')).toBe('true');
        expect(abfrage.get('kategorieId')).toBe('3');
        // Der Name ist nur Anzeige und geht nie an den Server.
        expect(abfrage.get('kategorieName')).toBeNull();
    });
});

describe('statusText', () => {
    it('nennt Laden, leer und den Ausschnitt', () => {
        expect(statusText({ laedt: true, gesamt: 5, seite: 0, groesse: 12, anzahl: 5 })).toBe('Artikel werden geladen...');
        expect(statusText({ laedt: false, gesamt: 0, seite: 0, groesse: 12, anzahl: 0 })).toBe('Keine Artikel gefunden.');
        expect(statusText({ laedt: false, gesamt: 30, seite: 2, groesse: 12, anzahl: 6 })).toBe('Zeige 25-30 von 30 Artikeln');
    });
});

describe('Anzeige-Helfer', () => {
    it('formatiert kg/m mit drei Nachkommastellen und laesst leere Werte leer', () => {
        expect(formatKg(1.5)).toBe('1,500');
        expect(formatKg(undefined)).toBe('');
        expect(formatKg(0)).toBe('');
    });

    it('liest die Einheit als Text oder Objekt', () => {
        expect(einheitText(undefined)).toBe('');
        expect(einheitText('lfm')).toBe('lfm');
        expect(einheitText({ name: 'STK', anzeigename: 'Stück' })).toBe('Stück');
        expect(einheitText({ name: 'STK' })).toBe('STK');
    });
});

describe('zeilenBeschriftungText', () => {
    it('oeffnet ohne Auswahl-Betrieb die Details', () => {
        expect(zeilenBeschriftungText(artikel, false, 'umschalten')).toBe('Details zu T-Stahl öffnen');
    });

    it('schaltet im Auswahl-Betrieb standardmaessig um', () => {
        expect(zeilenBeschriftungText(artikel, true, 'umschalten')).toBe('T-Stahl an- oder abwählen');
    });

    it('waehlt bei Einzelauswahl aus', () => {
        expect(zeilenBeschriftungText(artikel, true, 'auswaehlen')).toBe('T-Stahl auswählen');
    });
});
