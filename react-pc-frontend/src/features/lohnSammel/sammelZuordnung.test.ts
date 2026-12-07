import { describe, expect, it } from 'vitest';
import { erfolgText, pruefeSammel, speichernText, zeilenAusVorschlag, type SammelZeile } from './sammelZuordnung';

const NAMEN: Record<string, string> = { '7': 'Max Mustermann', '8': 'Erika Musterfrau' };
const regeln = { seitenGesamt: 6, name: (id: string) => NAMEN[id] ?? '', vorhandenGilt: true };
const zeile = (teil: Partial<SammelZeile>): SammelZeile => ({
    schluessel: 1, mitarbeiterId: '7', gefundenerName: 'Max Mustermann', seiten: '1', bruttolohn: '2.879,80',
    schonVorhanden: false, ausKi: false, ...teil,
});

describe('zeilenAusVorschlag', () => {
    it('macht aus jeder gefundenen Abrechnung eine Zeile im deutschen Format', () => {
        const zeilen = zeilenAusVorschlag({
            kiVerfuegbar: true, seitenGesamt: 3, monat: 11, jahr: 2026, hinweis: null,
            zuordnungen: [
                { mitarbeiterId: 7, gefundenerName: 'Max Mustermann', seiten: '1', bruttolohn: 2879.8, schonVorhanden: false },
                { mitarbeiterId: null, gefundenerName: 'Erika Musterfrau', seiten: '2-3', bruttolohn: null, schonVorhanden: true },
            ],
        }, 10);
        expect(zeilen).toEqual([
            { schluessel: 10, mitarbeiterId: '7', gefundenerName: 'Max Mustermann', seiten: '1', bruttolohn: '2.879,80', schonVorhanden: false, ausKi: true },
            { schluessel: 11, mitarbeiterId: '', gefundenerName: 'Erika Musterfrau', seiten: '2-3', bruttolohn: '', schonVorhanden: true, ausKi: true },
        ]);
    });
});

describe('pruefeSammel', () => {
    it('nimmt vollständige Zeilen zum Speichern', () => {
        const p = pruefeSammel([zeile({}), zeile({ schluessel: 2, mitarbeiterId: '8', seiten: '2-3', bruttolohn: '603' })], regeln);
        expect(p.grund).toBeNull();
        expect(p.speicherbar).toEqual([
            { mitarbeiterId: 7, seiten: '1', bruttolohn: 2879.8 },
            { mitarbeiterId: 8, seiten: '2-3', bruttolohn: 603 },
        ]);
    });

    it('lässt Mitarbeiter mit vorhandener Abrechnung weg', () => {
        const p = pruefeSammel([zeile({ schonVorhanden: true }), zeile({ schluessel: 2, mitarbeiterId: '8', seiten: '2' })], regeln);
        expect(p.zeilen[1].uebersprungen).toBe(true);
        expect(p.speicherbar.map(z => z.mitarbeiterId)).toEqual([8]);
        // Gilt der Vermerk nicht mehr (anderer Monat gewählt), zählt die Zeile wieder.
        expect(pruefeSammel([zeile({ schonVorhanden: true })], { ...regeln, vorhandenGilt: false }).speicherbar).toHaveLength(1);
    });

    it('meldet doppelte Mitarbeiter und doppelt vergebene Seiten an der späteren Zeile', () => {
        const doppelt = pruefeSammel([zeile({}), zeile({ schluessel: 2, seiten: '2' })], regeln);
        expect(doppelt.zeilen[2].fehler).toBe('Max Mustermann ist zweimal in der Liste.');
        expect(doppelt.grund).toBe('Max Mustermann ist zweimal in der Liste.');
        const ueberlappt = pruefeSammel([zeile({ seiten: '1-3' }), zeile({ schluessel: 2, mitarbeiterId: '8', seiten: '3-4' })], regeln);
        expect(ueberlappt.zeilen[1].fehler).toBeNull();
        expect(ueberlappt.zeilen[2].fehler).toBe('Seite 3 ist zwei Mitarbeitern zugeordnet.');
    });

    it('prüft Seiten und Bruttolohn wie beim Einzel-Nachtragen', () => {
        expect(pruefeSammel([zeile({ seiten: '9' })], regeln).zeilen[1].fehler).toBe('Seite 9 gibt es in der PDF nicht. Sie hat 6 Seiten.');
        expect(pruefeSammel([zeile({ bruttolohn: '0' })], regeln).zeilen[1].fehler).toBe('Der Bruttolohn muss über 0 € liegen.');
    });

    it('nennt Fehlendes nur als Grund, nicht als Fehler an der Zeile', () => {
        const ohneMitarbeiter = pruefeSammel([zeile({ mitarbeiterId: '', gefundenerName: 'Erika Musterfrau' })], regeln);
        expect(ohneMitarbeiter.zeilen[1].fehler).toBeNull();
        expect(ohneMitarbeiter.grund).toBe('Bitte für Erika Musterfrau einen Mitarbeiter wählen.');
        expect(pruefeSammel([zeile({ seiten: ' ' })], regeln).grund).toBe('Bitte für Max Mustermann die Seiten angeben.');
        expect(pruefeSammel([zeile({ bruttolohn: '' })], regeln).grund).toBe('Bitte für Max Mustermann den Bruttolohn eintragen.');
        expect(pruefeSammel([], regeln).grund).toBe('Keine Lohnabrechnung zum Speichern.');
    });
});

describe('Texte', () => {
    it('zählt im Knopf und in der Erfolgsmeldung richtig', () => {
        expect(speichernText(0)).toBe('Lohnabrechnungen speichern');
        expect(speichernText(1)).toBe('1 Lohnabrechnung speichern');
        expect(speichernText(5)).toBe('5 Lohnabrechnungen speichern');
        expect(erfolgText(5, { jahr: 2026, monat: 11 })).toBe('5 Lohnabrechnungen für November 2026 gespeichert.');
        expect(erfolgText(1, { jahr: 2026, monat: 11 })).toBe('1 Lohnabrechnung für November 2026 gespeichert.');
    });
});
