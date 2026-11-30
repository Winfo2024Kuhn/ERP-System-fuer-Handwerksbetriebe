import type { SatzVergleichZeile, StundensatzErgebnis } from './stundensatzTypen';

/**
 * Ergebnis wie vom Server, nur für Tests. Dummy-Daten (DSGVO): Max Mustermann.
 * Zahlen passen zueinander, damit Rechenweg-Tests stimmen.
 */
export function testErgebnis(teil: Partial<StundensatzErgebnis> = {}): StundensatzErgebnis {
    return {
        jahr: 2026,
        modus: 'HOCHRECHNUNG',
        lohnzeilen: [{
            mitarbeiterId: 3, name: 'Max Mustermann', istGeschaeftsfuehrer: false, beschaeftigungsart: 'Vollzeit',
            bruttoJahr: 40000, agAnteilSv: 8000, bgBeitrag: 1200, geldwerterVorteilJahr: 0, gesamtkosten: 49200,
            quelle: 'LOHNABRECHNUNG', bruttoIstDefault: false, lohnabrechnungenMonate: 0,
        }],
        stundenzeilen: [{
            mitarbeiterId: 3, name: 'Max Mustermann', istGeschaeftsfuehrer: false, sollstunden: 2080, urlaubsstunden: 240,
            krankheitsstunden: 80, interneStunden: 104, feiertagsstunden: 80, verkaeuflicheStunden: 1576,
            urlaubIstDefault: false, krankheitIstDefault: true, interneIstDefault: false, sollIstDefault: false, ausgeklammerteTage: 0, keineVerkaufbarenStunden: false,
            produktiveStundenProWoche: null, stundenAusWochenangabe: false, interneQuelle: 'ZEITBUCHUNGEN', interneAnteilProzent: 5.9,
        }],
        datenLuecken: [],
        gemeinkostenQuelle: 'BWA',
        bwaStand: { bwaId: 7, jahr: 2026, monat: 9, anzahlMonate: 9, hochgerechnet: true, faktor: 1.3333, leseQuelle: 'LOKAL' },
        gemeinkostenZeilen: [
            { schluessel: 'BWA:VERSICHERUNG_BEITRAG', bezeichnung: 'Versicherungen & Beiträge', betragAutomatisch: 4200, betragEigen: null, betrag: 4200, quelle: 'BWA', gestreckt: false, fehltVermutlich: false },
            { schluessel: 'BWA:FAHRZEUG', bezeichnung: 'Fahrzeuge', betragAutomatisch: 0, betragEigen: null, betrag: 0, quelle: 'BWA', gestreckt: false, fehltVermutlich: true },
        ],
        abschreibungFehlt: false,
        belegeVergleichSumme: 3100,
        zusatzkosten: [{ id: 1, bezeichnung: 'Rundfunkbeitrag', betragJahr: 220.32 }],
        lohnsummeGesamt: 49200,
        verkaeuflicheStundenGesamt: 1576,
        gemeinkostenGesamt: 4200,
        zusatzkostenGesamt: 220.32,
        selbstkostenProStunde: 34.02,
        einstellungen: { interneQuoteProzent: 5, gewinnProzent: 20, wagnisProzent: 3, gespeichert: true },
        abteilungen: [{ abteilungId: 2, name: 'Montage', aufschlagEuro: 4.5 }],
        wagnisEuroProStunde: 1.02,
        gewinnEuroProStunde: 6.8,
        verkaufspreisProStunde: 41.84,
        satzVergleich: [],
        anzahlZuNiedrig: 0,
        ...teil,
    };
}

/** Eine Zeile des Satz-Vergleichs, nur für Tests. */
export function testSatz(teil: Partial<SatzVergleichZeile> = {}): SatzVergleichZeile {
    return {
        arbeitsgangId: 4, bezeichnung: 'Schweißen', abteilungId: 2, abteilungName: 'Werkstatt',
        aktuellerSatz: 40, satzAusJahr: 2026, vorschlag: 46.34, differenzEuro: 6.34, differenzProzent: 15.9, zuNiedrig: true,
        ...teil,
    };
}
