import { describe, expect, it } from 'vitest';
import type { FilterFeld, FilterWerte, MitarbeiterFeld } from './berichtTypen';
import {
    gewaehlteIds, gewaehlteMitarbeiter, grundwerte, mitarbeiterFeld, mitarbeiterText, pruefeWerte, zeitraumAus, zeitraumHinweis, zusammenfassung,
} from './berichtWerte';

const MAX = { id: 1, name: 'Max Mustermann' };
const ERIKA = { id: 2, name: 'Erika Musterfrau' };
const ALLE = [MAX, ERIKA];

const werte = (teil: Partial<FilterWerte> = {}): FilterWerte => ({
    ...grundwerte(new Date(2026, 10, 5), { mitTagesliste: true }), ...teil,
});

const HEUTE = '2026-11-05';

const alleFeld: MitarbeiterFeld = { typ: 'mitarbeiter', min: 1, max: 50, alleVorauswaehlen: true };
const keinerFeld: MitarbeiterFeld = { ...alleFeld, alleVorauswaehlen: false };

describe('grundwerte', () => {
    it('nimmt den Vormonat und lässt die Mitarbeiter offen', () => {
        expect(werte()).toEqual({
            jahr: 2026, monat: 10, zeitraumArt: 'monat', von: '2026-10-01', bis: '2026-10-31',
            mitarbeiterIds: null, schalter: { mitTagesliste: true },
        });
    });
});

describe('Mitarbeiter-Auswahl', () => {
    it('findet das Mitarbeiter-Feld', () => {
        expect(mitarbeiterFeld([{ typ: 'monat' }, alleFeld])).toBe(alleFeld);
        expect(mitarbeiterFeld([{ typ: 'monat' }])).toBeUndefined();
    });
    it('wählt vor dem ersten Klick alle oder keinen vor', () => {
        expect(gewaehlteIds(alleFeld, werte(), ALLE)).toEqual([1, 2]);
        expect(gewaehlteIds(keinerFeld, werte(), ALLE)).toEqual([]);
        expect(gewaehlteIds(undefined, werte(), ALLE)).toEqual([]);
    });
    it('nimmt nach einer Änderung die eigene Auswahl', () => {
        expect(gewaehlteIds(alleFeld, werte({ mitarbeiterIds: [2] }), ALLE)).toEqual([2]);
    });
    it('löst IDs in Listenreihenfolge auf und lässt Unbekannte weg', () => {
        expect(gewaehlteMitarbeiter([2, 1, 99], ALLE)).toEqual([MAX, ERIKA]);
    });
    it('fasst lange Namenslisten zusammen', () => {
        expect(mitarbeiterText([])).toBe('keiner');
        expect(mitarbeiterText(ALLE)).toBe('Max Mustermann, Erika Musterfrau');
        const viele = [MAX, ERIKA, { id: 3, name: 'A' }, { id: 4, name: 'B' }];
        expect(mitarbeiterText(viele)).toBe('Max Mustermann, Erika Musterfrau und 2 weitere');
    });
});

describe('zeitraumAus', () => {
    it('rechnet Monat, Jahr und freien Zeitraum', () => {
        expect(zeitraumAus(werte({ zeitraumArt: 'monat', monat: 2, jahr: 2028 }))).toEqual({ von: '2028-02-01', bis: '2028-02-29' });
        expect(zeitraumAus(werte({ zeitraumArt: 'jahr' }))).toEqual({ von: '2026-01-01', bis: '2026-12-31' });
        expect(zeitraumAus(werte({ zeitraumArt: 'bereich', von: '2026-03-01', bis: '2026-03-15' }))).toEqual({ von: '2026-03-01', bis: '2026-03-15' });
    });
});

describe('pruefeWerte', () => {
    const felder: FilterFeld[] = [
        { typ: 'monat' }, { typ: 'zeitraum' }, keinerFeld, { typ: 'schalter', schluessel: 'mitTagesliste', beschriftung: 'Tagesliste' },
    ];
    it('ist zufrieden mit gültigen Werten', () => {
        expect(pruefeWerte(felder, werte(), 1, 2, HEUTE)).toBeNull();
    });
    it('verlangt einen gültigen Monat', () => {
        expect(pruefeWerte(felder, werte({ monat: 0 }), 1, 2, HEUTE)).toBe('Bitte einen Monat wählen.');
    });
    it('prüft den freien Zeitraum', () => {
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'bereich', von: '2026-10-31', bis: '2026-10-01' }), 1, 2, HEUTE))
            .toBe('Das Ende darf nicht vor dem Anfang liegen.');
    });
    it('verlangt mindestens einen und höchstens 50 Mitarbeiter', () => {
        expect(pruefeWerte(felder, werte(), 0, 60, HEUTE)).toBe('Bitte mindestens einen Mitarbeiter wählen.');
        expect(pruefeWerte(felder, werte(), 51, 60, HEUTE)).toBe('Bitte höchstens 50 Mitarbeiter auf einmal wählen.');
        // Ohne „alle erlaubt“ gilt die Grenze auch, wenn alle gewählt sind.
        expect(pruefeWerte(felder, werte(), 60, 60, HEUTE)).toBe('Bitte höchstens 50 Mitarbeiter auf einmal wählen.');
    });
    it('lehnt einen freien Zeitraum ab, der ganz in der Zukunft liegt', () => {
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'bereich', von: '2026-11-05', bis: '2026-11-30' }), 1, 2, HEUTE))
            .toBe('Für diesen Zeitraum gibt es noch keine Stunden. Bitte einen Zeitraum bis gestern wählen.');
    });
    it('verlangt beim ganzen Jahr mindestens einen vergangenen Monat', () => {
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'jahr' }), 1, 2, HEUTE)).toBeNull();
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'jahr', jahr: 2027 }), 1, 2, HEUTE)).toBe('In diesem Jahr ist noch kein Monat vorbei. Bitte ein früheres Jahr wählen.');
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'jahr', jahr: 2027 }), 1, 2, '2027-01-15')).toBe('In diesem Jahr ist noch kein Monat vorbei. Bitte ein früheres Jahr wählen.');
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'jahr', jahr: 2027 }), 1, 2, '2027-02-01')).toBeNull();
    });
    it('lehnt beim Monat den laufenden und künftige Monate ab', () => {
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'monat', monat: 11 }), 1, 2, HEUTE)).toBe('Dieser Monat ist noch nicht vorbei. Bitte einen vergangenen Monat wählen.');
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'monat', monat: 12 }), 1, 2, HEUTE)).toBe('Dieser Monat ist noch nicht vorbei. Bitte einen vergangenen Monat wählen.');
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'monat', monat: 10 }), 1, 2, HEUTE)).toBeNull();
        expect(pruefeWerte(felder, werte({ zeitraumArt: 'monat', monat: 11 }), 1, 2, '2026-12-01')).toBeNull();
    });
    it('erlaubt beim Steuerberater „alle“ auch über 50, eine Teilauswahl aber nicht', () => {
        const steuerberater: FilterFeld[] = [{ ...alleFeld, alleErlaubt: true }];
        expect(pruefeWerte(steuerberater, werte(), 60, 60, HEUTE)).toBeNull();
        expect(pruefeWerte(steuerberater, werte(), 50, 60, HEUTE)).toBeNull();
        expect(pruefeWerte(steuerberater, werte(), 51, 60, HEUTE)).toBe('Bitte höchstens 50 Mitarbeiter auswählen oder alle.');
    });
});

describe('zusammenfassung', () => {
    it('beschreibt jedes Feld in einer Zeile', () => {
        const felder: FilterFeld[] = [
            { typ: 'monat' }, { typ: 'zeitraum' }, keinerFeld,
            { typ: 'schalter', schluessel: 'mitTagesliste', beschriftung: 'Tagesliste' },
            { typ: 'schalter', schluessel: 'mitUnterschrift', beschriftung: 'Unterschriftszeile' },
        ];
        expect(zusammenfassung(felder, werte(), [MAX], HEUTE)).toEqual([
            ['Monat', 'Oktober 2026'],
            ['Zeitraum', 'Oktober 2026'],
            ['Mitarbeiter (1)', 'Max Mustermann'],
            ['Tagesliste', 'ja'],
            ['Unterschriftszeile', 'nein'],
        ]);
    });
    it('nennt ganzes Jahr und freien Zeitraum', () => {
        expect(zusammenfassung([{ typ: 'zeitraum' }], werte({ zeitraumArt: 'jahr', jahr: 2025 }), [], HEUTE)).toEqual([['Zeitraum', 'Ganzes Jahr 2025']]);
        expect(zusammenfassung([{ typ: 'zeitraum' }], werte({ zeitraumArt: 'bereich', von: '2026-03-01', bis: '2026-03-15' }), [], HEUTE))
            .toEqual([['Zeitraum', '01.03.2026 bis 15.03.2026']]);
    });
    it('zeigt den tatsächlichen Zeitraum, wenn die Auswahl bis heute oder später reicht', () => {
        const zeitraum: FilterFeld[] = [{ typ: 'zeitraum' }];
        expect(zusammenfassung(zeitraum, werte({ zeitraumArt: 'jahr' }), [], '2026-12-02'))
            .toEqual([['Zeitraum', 'Ganzes Jahr 2026 (bis 30.11.2026)']]);
        // Ganzes Jahr: nur vergangene Monate, also Ende des Vormonats statt gestern.
        expect(zusammenfassung(zeitraum, werte({ zeitraumArt: 'jahr' }), [], HEUTE))
            .toEqual([['Zeitraum', 'Ganzes Jahr 2026 (bis 31.10.2026)']]);
        expect(zusammenfassung(zeitraum, werte({ zeitraumArt: 'bereich', von: '2026-10-01', bis: '2026-12-31' }), [], HEUTE))
            .toEqual([['Zeitraum', '01.10.2026 bis 04.11.2026']]);
    });
});

describe('zeitraumHinweis', () => {
    it('nennt beim ganzen Jahr das Ende des Vormonats', () => {
        expect(zeitraumHinweis(werte({ zeitraumArt: 'jahr' }), '2026-12-02'))
            .toBe('Der Bericht endet am 30.11.2026 (Ende des Vormonats).');
        expect(zeitraumHinweis(werte({ zeitraumArt: 'jahr' }), HEUTE))
            .toBe('Der Bericht endet am 31.10.2026 (Ende des Vormonats).');
        expect(zeitraumHinweis(werte({ zeitraumArt: 'jahr', jahr: 2025 }), HEUTE)).toBeNull();
    });
    it('nennt beim freien Zeitraum das Ende gestern, wenn er bis heute oder später reicht', () => {
        expect(zeitraumHinweis(werte({ zeitraumArt: 'bereich', von: '2026-11-01', bis: '2026-12-01' }), '2026-12-01'))
            .toBe('Der Bericht endet am 30.11.2026. Tage ab heute sind noch offen und kommen nicht in den Bericht.');
    });
    it('schweigt beim Monat (den laufenden lehnt die Prüfung ab)', () => {
        expect(zeitraumHinweis(werte({ zeitraumArt: 'monat', monat: 11 }), HEUTE)).toBeNull();
    });
    it('schweigt bei einem Zeitraum in der Vergangenheit', () => {
        expect(zeitraumHinweis(werte(), HEUTE)).toBeNull();
        expect(zeitraumHinweis(werte({ zeitraumArt: 'bereich', von: '2026-11-01', bis: '2026-11-04' }), HEUTE)).toBeNull();
    });
    it('schweigt, wenn der ganze Zeitraum in der Zukunft liegt (das meldet die Prüfung)', () => {
        expect(zeitraumHinweis(werte({ zeitraumArt: 'jahr', jahr: 2027 }), HEUTE)).toBeNull();
    });
    it('schweigt bei unvollständigem Zeitraum', () => {
        expect(zeitraumHinweis(werte({ zeitraumArt: 'bereich', von: '', bis: '2026-12-31' }), HEUTE)).toBeNull();
    });
});
