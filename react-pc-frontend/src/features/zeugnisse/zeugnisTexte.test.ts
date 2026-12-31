import { describe, expect, it } from 'vitest';
import { angabenText, offeneSeitenText, positionText, seitenText, wartendeText, zuordnungText } from './zeugnisTexte';
import { positionRef, zeile, zuordnung } from './zeugnisTestdaten';

describe('Texte der Werkstoffzeugnisse', () => {
    it('nennt offene Seiten einzeln und gesammelt', () => {
        expect(offeneSeitenText([])).toBeNull();
        expect(offeneSeitenText([4])).toBe('Seite 4 gehört zu keinem Zeugnis.');
        expect(offeneSeitenText([4, 5, 7])).toBe('Die Seiten 4-5, 7 gehören zu keinem Zeugnis.');
    });

    it('beschriftet die Seiten eines Teils', () => {
        expect(seitenText(null)).toBe('Ganze Datei');
        expect(seitenText('3')).toBe('Seite 3');
        expect(seitenText('1-2,4')).toBe('Seiten 1-2, 4');
    });

    it('sagt, wie eine Zeile zugeordnet ist', () => {
        expect(zuordnungText(zuordnung({ stand: 'ZUGEORDNET', herkunft: 'AUTOMATISCH' }))).toBe('Automatisch zugeordnet');
        expect(zuordnungText(zuordnung({ stand: 'ZUGEORDNET', herkunft: 'HAND', von: 'Max Mustermann', am: '2026-11-02T10:00:00' })))
            .toBe('Von Hand zugeordnet, Max Mustermann am 02.11.2026');
        expect(zuordnungText(zuordnung({ stand: 'ZUGEORDNET', herkunft: 'HAND' }))).toBe('Von Hand zugeordnet');
        expect(zuordnungText(zuordnung({ stand: 'VORSCHLAG' }))).toBe('Vorschlag');
        expect(zuordnungText(zuordnung({ stand: 'OFFEN' }))).toBe('Noch keine passende Position gefunden');
        expect(zuordnungText(zuordnung({ stand: 'KEINE', herkunft: 'HAND', von: 'Max Mustermann', am: '2026-11-02' })))
            .toBe('Gehört zu keiner Position, Max Mustermann am 02.11.2026');
    });

    it('beschreibt Positionen und Zeilen ohne leere Felder', () => {
        expect(positionText(positionRef())).toBe('Rechnung RE-2026-100, Pos. 1: Flachstahl 50x5');
        expect(positionText(positionRef({ dokumentTyp: 'LIEFERSCHEIN', dokumentNummer: null }))).toBe('Lieferschein, Pos. 1: Flachstahl 50x5');
        expect(angabenText(zeile())).toBe('S235JR · Charge 123456 · 50 x 5 · 12\u00a0Stk');
        expect(angabenText(zeile({ werkstoff: null, charge: ' ', menge: null }))).toBe('50 x 5');
    });

    it('zählt wartende Zeugnisse in Ein- und Mehrzahl', () => {
        expect(wartendeText(1)).toBe('1 Zeugnis wartet auf deine Zuordnung');
        expect(wartendeText(3)).toBe('3 Zeugnisse warten auf deine Zuordnung');
    });
});
