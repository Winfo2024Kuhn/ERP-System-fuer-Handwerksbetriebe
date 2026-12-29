/** Regeln und Texte der früheren Stände von Planungsdateien. DSGVO: nur Dummy-Daten. */
import { describe, expect, it } from 'vitest';
import type { ProjektDokument } from '../../../types';
import {
    anlassText, letzterFehlerText, passendeDateien, speicherHinweis, staendeFehlenText, summeGroesse,
    wiederherstellenFrage, ausschaltenFrage,
} from './dateiStaende';

const MB = 1024 * 1024;
const datei = (name: string, groesse = 3) => new File([new Uint8Array(groesse)], name);
const dok = (teil: Partial<ProjektDokument>) => ({
    id: 1, originalDateiname: 'Kalkulation.xlsx', url: '/api/dokumente/abc-1.xlsx', dokumentGruppe: 'PLANUNGSDOKUMENTE', ...teil,
}) as ProjektDokument;

describe('passende Dateien', () => {
    it('nimmt nur Excel, HiCAD und Tenado, egal ob groß oder klein geschrieben', () => {
        const alle = ['a.xls', 'b.XLSX', 'c.xlsm', 'd.SZA', 'e.tcd', 'f.pdf', 'g.png', 'xlsx', 'h.xlsx.pdf'].map(n => datei(n));
        expect(passendeDateien(alle).map(f => f.name)).toEqual(['a.xls', 'b.XLSX', 'c.xlsm', 'd.SZA', 'e.tcd']);
        expect(summeGroesse([datei('a.xls', 3), datei('b.xls', 4)])).toBe(7);
    });
});

describe('speicherHinweis', () => {
    it('nennt jetzige Größe und zusätzlichen Speicher', () => {
        expect(speicherHinweis(4 * MB)).toBe('Das braucht bis zu fünfmal so viel Speicher zusätzlich: jetzt 4,0 MB, mit Ständen bis zu 20,0 MB mehr.');
        expect(speicherHinweis(2 * MB, 9 * MB)).toContain('jetzt 2,0 MB, mit Ständen bis zu 9,0 MB mehr');
    });
});

describe('Texte', () => {
    it('übersetzt den Anlass in Worte', () => {
        expect(anlassText('EINGESCHALTET')).toBe('Erster Stand beim Einschalten');
        expect(anlassText('GEAENDERT')).toBe('Datei geändert');
        expect(anlassText('VOR_WIEDERHERSTELLEN')).toBe('Vor dem Wiederherstellen gesichert');
        expect(anlassText('WIEDERHERGESTELLT')).toBe('Wiederhergestellt');
        expect(anlassText('NEU_VOM_SERVER')).toBe('');
    });

    it('warnt nur, wenn Stände bei einer passenden Datei fehlen', () => {
        const pdf = dok({ originalDateiname: 'Plan.pdf', staendeAktiv: false });
        expect(staendeFehlenText([dok({ staendeAktiv: true }), pdf])).toBeNull();
        expect(staendeFehlenText([dok({ staendeAktiv: false }), pdf])).toBe(
            '„Kalkulation.xlsx“ ist hochgeladen, frühere Stände werden aber noch nicht aufgehoben. Schalte das an der Datei über „Frühere Stände“ ein.');
        expect(staendeFehlenText([dok({}), dok({ id: 2, originalDateiname: 'Tor.sza' })])).toMatch(/^2 Dateien sind hochgeladen, .* an jeder Datei über „Frühere Stände“ ein\.$/);
    });

    it('fragt vor dem Wiederherstellen mit Zeitpunkt, Warnung und Sicherung nach', () => {
        const frage = wiederherstellenFrage('Tor.sza', '2026-12-29T14:30:00');
        expect(frage.standardFokus).toBe('abbrechen');
        expect(frage.message).toContain('„Tor.sza“');
        expect(frage.message).toContain('29.12.2026, 14:30 Uhr');
        expect(frage.message).toContain('Excel, HiCAD oder Tenado');
        expect(frage.message).toContain('Schließ die Datei vorher überall');
        expect(frage.message).toContain('Sonst können deine Änderungen verloren gehen oder den Stand wieder überschreiben.');
        expect(frage.message).toContain('vorher als Stand gesichert');
    });

    it('erklärt, warum der letzte Stand fehlt, und schweigt bei leeren und unbekannten Werten', () => {
        expect(letzterFehlerText('KEIN_PLATZ')).toBe('Der letzte Stand konnte nicht gespeichert werden: Auf dem Server ist zu wenig Speicherplatz frei. Schaff Platz, dann geht es von selbst weiter.');
        expect(letzterFehlerText('NICHT_LESBAR')).toBe('Der letzte Stand konnte nicht gespeichert werden: Die Datei ließ sich nicht lesen. Das Programm versucht es von selbst wieder.');
        for (const wert of [null, undefined, '', 'NEU_VOM_SERVER', 'toString']) expect(letzterFehlerText(wert)).toBeNull();
    });

    it('fragt vor dem Ausschalten als Gefahr nach', () => {
        const frage = ausschaltenFrage('Tor.sza');
        expect(frage).toMatchObject({ variant: 'danger', standardFokus: 'abbrechen', confirmLabel: 'Stände löschen' });
        expect(frage.message).toBe('Alle aufgehobenen Stände von „Tor.sza“ werden gelöscht. Das geht nicht rückgängig. Die Datei selbst bleibt.');
    });

    it('sagt nie „Version“ und nutzt keine Gedankenstriche', () => {
        const alles = [wiederherstellenFrage('a.xls', '2026-12-29T14:30:00'), ausschaltenFrage('a.xls'), speicherHinweis(MB), staendeFehlenText([dok({})])];
        expect(JSON.stringify(alles)).not.toMatch(/version| [–—] /i);
    });
});
