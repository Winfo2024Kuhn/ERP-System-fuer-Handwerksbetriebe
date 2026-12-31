import { describe, expect, it } from 'vitest';
import {
    aendereTeil, entwurfAus, entwurfSperrgrund, fuegeTeilHinzu, istGeaendert, loescheTeil, offeneSeitenIn, passeEntwurfAn, schalteSeite, teilLoeschGrund, verschiebeZeile, zuAnfrage,
} from './aufteilungEntwurf';
import { teil, zeile, zeugnis } from './zeugnisTestdaten';

const start = () => entwurfAus(zeugnis());

describe('Aufteilung bearbeiten: Entwurf', () => {
    it('übernimmt die Teile; ein Teil ohne Seitenangabe bekommt alle Seiten', () => {
        expect(start().teile.map(t => [t.id, t.seiten, t.zeilen.map(z => z.id)])).toEqual([[1, '1', [101]], [2, '2-3', [102]]]);
        expect(entwurfAus(zeugnis({ teile: [teil({ seiten: null })] })).teile[0].seiten).toBe('1-4');
    });

    it('nimmt per Klick eine Seite dazu und wieder weg', () => {
        const mit = schalteSeite(start(), start().teile[0].schluessel, 4);
        expect(mit.teile[0].seiten).toBe('1,4');
        expect(schalteSeite(mit, mit.teile[0].schluessel, 1).teile[0].seiten).toBe('4');
    });

    it('lässt ungültigen Text beim Klick stehen, statt ihn zu überschreiben', () => {
        const e = start();
        e.teile[0].seiten = '1,x';
        expect(schalteSeite(e, e.teile[0].schluessel, 2).teile[0].seiten).toBe('1,x');
    });

    it('nennt die Seiten, die zu keinem Teil gehören', () => {
        expect(offeneSeitenIn(start(), 4)).toEqual([4]);
        expect(offeneSeitenIn(schalteSeite(start(), start().teile[1].schluessel, 4), 4)).toEqual([]);
    });

    it('löscht einen Teil erst, wenn seine Zeilen verschoben sind, und nie den letzten', () => {
        const e = start();
        expect(teilLoeschGrund(e, e.teile[1])).toBe('Verschieb erst die Zeilen in einen anderen Teil.');
        const verschoben = verschiebeZeile(e, 102, e.teile[0].schluessel);
        expect(verschoben.teile[0].zeilen.map(z => z.id)).toEqual([101, 102]);
        expect(teilLoeschGrund(verschoben, verschoben.teile[1])).toBeNull();
        const einer = loescheTeil(verschoben, verschoben.teile[1].schluessel);
        expect(einer.teile).toHaveLength(1);
        expect(teilLoeschGrund({ ...einer, teile: [{ ...einer.teile[0], zeilen: [] }] }, einer.teile[0])).toBe('Mindestens ein Teil muss bleiben.');
    });

    it('fügt einen neuen Teil mit den noch freien Seiten hinzu', () => {
        const mit = fuegeTeilHinzu(start(), 4);
        expect(mit.teile[2]).toMatchObject({ id: null, seiten: '4', bezeichnung: '', zeilen: [] });
        expect(new Set(mit.teile.map(t => t.schluessel)).size).toBe(3);
    });

    it('sperrt das Speichern mit Grund, bis alles stimmt', () => {
        expect(entwurfSperrgrund(start(), 4)).toBeNull();
        const e = start();
        expect(entwurfSperrgrund({ ...e, teile: [{ ...e.teile[0], seiten: '' }, e.teile[1]] }, 4)).toBe('Teil 1: Bitte die Seiten angeben.');
        expect(entwurfSperrgrund({ ...e, teile: [e.teile[0], { ...e.teile[1], seiten: '9' }] }, 4)).toBe('Teil 2: Seite 9 gibt es in der PDF nicht. Sie hat 4 Seiten.');
        expect(entwurfSperrgrund({ ...e, teile: [{ ...e.teile[0], bezeichnung: ' ' }] }, 4)).toBe('Teil 1: Bitte eine Bezeichnung angeben.');
    });

    it('nimmt bis 200 Zeichen Seiten an; ein Klick zu viel lässt sich wieder zurücknehmen', () => {
        const mitSeiten = (seiten: string) => ({ ...start(), teile: [{ ...start().teile[0], seiten }, start().teile[1]] });
        const ungerade = (anzahl: number) => Array.from({ length: anzahl }, (_, i) => i * 2 + 1).join(',');
        expect(ungerade(64)).toHaveLength(200);
        expect(entwurfSperrgrund(mitSeiten(ungerade(64)), 300)).toBeNull();
        const zuLang = mitSeiten(ungerade(65));
        expect(entwurfSperrgrund(zuLang, 300)).toBe('Teil 1: Die Seitenangabe ist zu lang (höchstens 200 Zeichen).');
        const zurueck = schalteSeite(zuLang, zuLang.teile[0].schluessel, 129);
        expect(zurueck.teile[0].seiten).toBe(ungerade(64));
        expect(entwurfSperrgrund(zurueck, 300)).toBeNull();
    });

    it('baut die Anfrage mit Version, allen Zeilen und sauberen Feldern', () => {
        const e = start();
        const mit = { ...e, teile: [{ ...e.teile[0], bezeichnung: '  Flachstahl ', art: ' ' }, e.teile[1]] };
        expect(zuAnfrage(mit)).toEqual({ version: 3, teile: [
            { id: 1, seiten: '1', bezeichnung: 'Flachstahl', art: null, zeilenIds: [101] },
            { id: 2, seiten: '2-3', bezeichnung: 'Rundstahl S355J2', art: '3.1', zeilenIds: [102] },
        ] });
    });

    it('behält nach einer fremden Änderung die Eingaben und passt nur Version, Teile und Zeilen an', () => {
        const e = start();
        const meins = { ...e, teile: [{ ...e.teile[0], bezeichnung: 'Meine Bezeichnung' }, e.teile[1]] };
        // Inzwischen neu: Teil 2 heißt jetzt 9, Zeile 102 ist weg, Zeile 103 ist neu.
        const neu = zeugnis({ version: 4, teile: [teil(), teil({ id: 9, nr: 2, zeilen: [zeile({ id: 103 })] })] });
        const angepasst = passeEntwurfAn(meins, neu);
        expect(angepasst.version).toBe(4);
        expect(angepasst.teile.map(t => [t.id, t.bezeichnung, t.zeilen.map(z => z.id)])).toEqual([
            [1, 'Meine Bezeichnung', [101, 103]], [null, 'Rundstahl S355J2', []],
        ]);
    });

    it('lässt Platzhalter weg: kein Material zum Verschieben, und der Teil lässt sich löschen', () => {
        const leer = teil({ id: 2, zeilen: [zeile({ id: 200, platzhalter: true })] });
        const stand = zeugnis({ teile: [teil(), leer] });
        const e = entwurfAus(stand);
        expect(e.teile[1].zeilen).toEqual([]);
        expect(teilLoeschGrund(e, e.teile[1])).toBeNull();
        expect(zuAnfrage(e).teile.map(t => t.zeilenIds)).toEqual([[101], []]);
        expect(istGeaendert(e, stand)).toBe(false);
        // Auch ein neuer Platzhalter nach fremder Änderung rutscht nicht in den ersten Teil.
        expect(passeEntwurfAn(start(), stand).teile[0].zeilen.map(z => z.id)).toEqual([101]);
    });

    it('erkennt, ob beim Schließen etwas verloren ginge', () => {
        const e = start();
        const [a, b] = e.teile.map(t => t.schluessel);
        expect(istGeaendert(e, zeugnis())).toBe(false);
        expect(istGeaendert(aendereTeil(e, a, { bezeichnung: 'Anders' }), zeugnis())).toBe(true);
        expect(istGeaendert(fuegeTeilHinzu(e, 4), zeugnis())).toBe(true);
        expect(istGeaendert(verschiebeZeile(e, 101, b), zeugnis())).toBe(true);
        // Hin und wieder zurück ist keine Änderung, auch wenn die Reihenfolge anders ist.
        const zwei = zeugnis({ teile: [teil({ zeilen: [zeile(), zeile({ id: 103 })] }), teil({ id: 2, zeilen: [] })] });
        const hinUndZurueck = verschiebeZeile(verschiebeZeile(entwurfAus(zwei), 101, 't2'), 101, 't1');
        expect(istGeaendert(hinUndZurueck, zwei)).toBe(false);
    });
});
