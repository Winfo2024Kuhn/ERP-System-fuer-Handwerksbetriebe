import { describe, expect, it } from 'vitest';
import {
    SICHTBAR_ANFANGS, eintragSchluessel, keinLohnLabel, keinLohnText, nachtragenLabel, keineImJahrText, kopfText, nachMonatGruppiert, sichtbareEintraege, zeilenText,
} from './lohnLueckenRegeln';
import type { FehlendeLohnabrechnung } from './erfolgsanalyseTypen';

const eintrag = (monat: number, mitarbeiterId = 4, mitarbeiterName = 'Max Mustermann'): FehlendeLohnabrechnung =>
    ({ mitarbeiterId, mitarbeiterName, jahr: 2026, monat });

describe('Texte', () => {
    it('zählt in Einzahl und Mehrzahl', () => {
        expect(kopfText(1)).toBe('Es fehlt 1 Lohnabrechnung. „Bleibt übrig“ ist dadurch zu hoch.');
        expect(kopfText(3)).toBe('Es fehlen 3 Lohnabrechnungen. „Bleibt übrig“ ist dadurch zu hoch.');
    });
    it('nennt das Jahr ohne Abrechnungen', () => {
        expect(keineImJahrText(2025)).toBe('Für 2025 sind keine Lohnabrechnungen hinterlegt. Die Löhne fehlen in den Ausgaben, „Bleibt übrig“ ist dadurch zu hoch.');
    });
    it('beschreibt Zeile und Vermerk mit Monat und Name', () => {
        expect(zeilenText(eintrag(3))).toBe('März 2026 · Max Mustermann');
        expect(keinLohnText(eintrag(3))).toBe('Für Max Mustermann wird im März 2026 kein Lohn erwartet.');
    });
    it('benennt die Zeilenknöpfe für Screenreader mit Name und Monat', () => {
        expect(nachtragenLabel(eintrag(3))).toBe('Lohn für Max Mustermann, März 2026 nachtragen');
        expect(keinLohnLabel(eintrag(3))).toBe('Für Max Mustermann im März 2026 keinen Lohn erwarten');
    });
});

describe('sichtbareEintraege', () => {
    const liste = Array.from({ length: 7 }, (_, i) => eintrag(1 + (i % 3), i + 1));

    it('zeigt anfangs nur die ersten fünf und nennt die Gesamtzahl', () => {
        const ergebnis = sichtbareEintraege(liste, new Set(), false);
        expect(SICHTBAR_ANFANGS).toBe(5);
        expect(ergebnis.zeilen).toHaveLength(5);
        expect(ergebnis.anzahl).toBe(7);
        expect(ergebnis.gekuerzt).toBe(true);
    });

    it('zeigt aufgeklappt alle', () => {
        expect(sichtbareEintraege(liste, new Set(), true)).toMatchObject({ anzahl: 7, gekuerzt: false });
        expect(sichtbareEintraege(liste, new Set(), true).zeilen).toHaveLength(7);
    });

    it('blendet vermerkte Einträge sofort aus', () => {
        const weg = new Set([eintragSchluessel(liste[0])]);
        const ergebnis = sichtbareEintraege(liste, weg, true);
        expect(ergebnis.anzahl).toBe(6);
        expect(ergebnis.zeilen).not.toContainEqual(liste[0]);
    });
});

describe('nachMonatGruppiert', () => {
    it('fasst Einträge eines Monats zusammen und behält die Reihenfolge des Servers', () => {
        const gruppen = nachMonatGruppiert([eintrag(2, 4), eintrag(2, 5, 'Erika Mustermann'), eintrag(3, 4)]);
        expect(gruppen.map(g => [g.titel, g.eintraege.length])).toEqual([['Februar 2026', 2], ['März 2026', 1]]);
    });
});
