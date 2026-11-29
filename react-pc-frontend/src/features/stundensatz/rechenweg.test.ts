import { describe, expect, it } from 'vitest';
import { kostenQuelleText, rechenweg, uebernehmenSperrgrund } from './rechenweg';
import { testErgebnis } from './stundensatzTestdaten';

describe('rechenweg', () => {
    it('zählt Lohn, laufende und zusätzliche Kosten zusammen und nimmt die Stundensätze vom Server', () => {
        const weg = rechenweg(testErgebnis());
        expect(weg.kostenImJahr).toBe(53620.32);
        expect(weg.selbstkosten).toBe(34.02);
        expect(weg.verkaufspreis).toBe(41.84);
        expect(weg.abteilungen).toEqual([{ abteilungId: 2, name: 'Montage', aufschlag: 4.5, endsatz: 46.34 }]);
    });
});

describe('uebernehmenSperrgrund', () => {
    it('sperrt ohne verkaufbare Stunden mit Grund', () => {
        expect(uebernehmenSperrgrund(testErgebnis({ verkaeuflicheStundenGesamt: 0 })))
            .toBe('Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen.');
    });

    it('sperrt, wenn ein Abschlag den Satz einer Abteilung auf 0 oder darunter drückt', () => {
        const ergebnis = testErgebnis({ abteilungen: [{ abteilungId: 2, name: 'Montage', aufschlagEuro: -41.84 }] });
        expect(uebernehmenSperrgrund(ergebnis)).toBe('Der Abschlag bei Montage ist so groß wie der Stundensatz. Bitte in Schritt 4 verringern.');
    });

    it('gibt frei, wenn alles passt', () => {
        expect(uebernehmenSperrgrund(testErgebnis())).toBeNull();
    });
});

describe('kostenQuelleText', () => {
    it('nennt Monat, Jahr und Hochrechnung bei einer BWA im laufenden Jahr', () => {
        expect(kostenQuelleText(testErgebnis()))
            .toBe('Aus der Summen- und Saldenliste September 2026, aufs Jahr hochgerechnet (× 12/9).');
    });

    it('sagt „ganzes Jahr“, wenn nicht hochgerechnet wird', () => {
        const ergebnis = testErgebnis({ jahr: 2025, bwaStand: { bwaId: 7, jahr: 2025, monat: 12, anzahlMonate: 12, hochgerechnet: false, faktor: 1, leseQuelle: 'LOKAL' } });
        expect(kostenQuelleText(ergebnis)).toBe('Aus der Summen- und Saldenliste Dezember 2025, ganzes Jahr.');
        const jahreswerte = testErgebnis({ jahr: 2025, bwaStand: { bwaId: 7, jahr: 2025, monat: null, anzahlMonate: 12, hochgerechnet: false, faktor: 1, leseQuelle: 'HAND' } });
        expect(kostenQuelleText(jahreswerte)).toBe('Aus der Summen- und Saldenliste 2025, ganzes Jahr.');
    });

    it('erklärt, dass ohne BWA die Belege zählen', () => {
        expect(kostenQuelleText(testErgebnis({ gemeinkostenQuelle: 'BELEGE', bwaStand: null })))
            .toBe('Für 2026 liegt noch keine BWA vor. Die Kosten kommen aus den Belegen im Programm.');
    });
});
