import { describe, expect, it } from 'vitest';
import { beispielErweiterung, beispielMenuepunkt } from '../test/beispielErweiterung';
import { ERWEITERUNGS_FUNDE } from './gefunden';
import { gueltigeErweiterungen, pruefeErweiterungen } from './pruefen';
import type { Erweiterung, ErweiterungsSeite } from './typen';

const seite = () => null;
const fund = (erweiterung: unknown, ordner = 'beispiel') => ({ ordner, erweiterung });
const fehler = (teile: Partial<Erweiterung>) => pruefeErweiterungen([fund(beispielErweiterung(teile))]);
const mitPfaden = (...pfade: string[]): Partial<Erweiterung> => ({ menue: [], seiten: pfade.map((pfad): ErweiterungsSeite => ({ pfad, seite })) });

describe('Die in diesem Stand gefundenen Erweiterungen', () => {
    // Im Core liegt keine. Beim Bau für einen Betrieb fällt hier ein Fehler in dessen Erweiterung auf.
    it('halten den Vertrag ein', () => {
        expect(pruefeErweiterungen(ERWEITERUNGS_FUNDE)).toEqual([]);
    });
});

describe('pruefeErweiterungen', () => {
    it('ist ohne Erweiterung und bei einer richtigen zufrieden', () => {
        expect(pruefeErweiterungen([])).toEqual([]);
        expect(fehler({})).toEqual([]);
        expect(fehler(mitPfaden('/erweiterungen/beispiel/auftrag', '/erweiterungen/beispiel/auftrag/:id'))).toEqual([]);
    });

    it.each(['Beispiel', '1beispiel', 'bei-spiel', '', 'a'.repeat(31)])('lehnt den Namen „%s“ ab', (name) => {
        const erweiterung = { name, seiten: [], menue: [] };
        expect(pruefeErweiterungen([fund(erweiterung, name)]).join()).toContain('Name');
    });

    it('verlangt den Ordnernamen als Namen', () => {
        expect(pruefeErweiterungen([fund(beispielErweiterung(), 'anders')]).join()).toContain('heißt „beispiel“, der Ordner aber „anders“');
    });

    it('meldet einen doppelten Namen bei beiden', () => {
        const meldungen = pruefeErweiterungen([fund(beispielErweiterung()), fund(beispielErweiterung())]);
        expect(meldungen.filter((m) => m.includes('mehrfach'))).toHaveLength(2);
    });

    it.each([
        '/projekte', '/erweiterungen/anders/planung', '/erweiterungen/beispiel', '/erweiterungen/beispielzwei/planung', 'erweiterungen/beispiel/planung',
    ])('lehnt die Seite „%s“ außerhalb des eigenen Bereichs ab', (pfad) => {
        expect(fehler(mitPfaden(pfad)).join()).toContain('muss mit /erweiterungen/beispiel/ beginnen');
    });

    // Ein Schrägstrich am Ende oder „..“ würde am Bereichsschutz vorbeiführen.
    it.each(['', 'planung/', 'planung//heute', '../../kasse', 'planung?tag=1', '*', ':'])('lehnt den Seitenpfad „%s“ ab', (rest) => {
        expect(fehler(mitPfaden(`/erweiterungen/beispiel/${rest}`))).toHaveLength(1);
    });

    it('meldet doppelte Seitenpfade, auch mit anders benanntem Parameter', () => {
        expect(fehler(mitPfaden('/erweiterungen/beispiel/a/:id', '/erweiterungen/beispiel/a/:nr')).join()).toContain('doppelt');
    });

    it('meldet ein Menüziel ohne passende Seite', () => {
        expect(fehler({ menue: [beispielMenuepunkt({}, 'fehlt')] }).join()).toContain('keine Seite');
        expect(fehler({ menue: [beispielMenuepunkt({}, 'planung?ansicht=woche')] }).join()).toContain('keine Seite');
        expect(fehler({ menue: [beispielMenuepunkt({}, 'planung/')] }).join()).toContain('keine Seite');
    });

    it('meldet zwei Menüpunkte mit demselben Ziel, auch in verschiedenen Kategorien', () => {
        const menue = [beispielMenuepunkt(), beispielMenuepunkt({ kategorie: 'Werkstatt' }, 'planung', 'Nochmal')];
        expect(fehler({ menue })).toEqual([expect.stringContaining('„Nochmal“ (/erweiterungen/beispiel/planung) hat dasselbe Ziel')]);
    });

    it('nimmt ein Menüziel an, das auf eine Seite mit Parameter passt', () => {
        expect(fehler({ seiten: [{ pfad: '/erweiterungen/beispiel/liste/:art', seite }], menue: [beispielMenuepunkt({}, 'liste/offen')] })).toEqual([]);
        expect(fehler({ seiten: [{ pfad: '/erweiterungen/beispiel/liste/:art', seite }], menue: [beispielMenuepunkt({}, 'liste/:art')] })).toHaveLength(1);
    });

    it.each([
        ['kein Default-Export', undefined],
        ['null', null],
        ['Seiten fehlen', { name: 'beispiel', menue: [] }],
        ['Menü fehlt', { name: 'beispiel', seiten: [] }],
        ['leere Seite', { name: 'beispiel', seiten: [null], menue: [] }],
        ['Seite ohne Komponente', { name: 'beispiel', seiten: [{ pfad: '/erweiterungen/beispiel/a' }], menue: [] }],
        ['Menüpunkt ohne Eintrag', { ...beispielErweiterung(), menue: [{ kategorie: 'A', gruppe: 'B' }] }],
        ['Menüpunkt ohne Gruppe', { ...beispielErweiterung(), menue: [{ ...beispielMenuepunkt(), gruppe: '' }] }],
        ['Menüpunkt ohne Symbol', { ...beispielErweiterung(), menue: [beispielMenuepunkt({ eintrag: { ...beispielMenuepunkt().eintrag, icon: undefined as never } })] }],
    ])('meldet unvollständige Angaben statt abzustürzen: %s', (_fall, erweiterung) => {
        expect(pruefeErweiterungen([fund(erweiterung)])).not.toEqual([]);
        expect(gueltigeErweiterungen([fund(erweiterung)])).toEqual([]);
    });
});

describe('gueltigeErweiterungen', () => {
    it('lässt nur die fehlerhafte weg', () => {
        const gut = beispielErweiterung();
        expect(gueltigeErweiterungen([fund({ name: 'kaputt' }, 'kaputt'), fund(gut)])).toEqual([gut]);
    });
});
