/**
 * Rechnen und Prüfen für das Fenster „Aufschläge“, ohne React und ohne Netzwerk.
 *
 * Es gilt (wie im Backend, `AufschlagService`): der eigene Aufschlag des Ordners, sonst der des nächsten Ordners darüber,
 * sonst der für alle Artikel. 0 ist ein eigener Wert, leer heißt „nicht eingestellt“.
 * Ein Aufschlag direkt am Artikel geht allem vor und kommt hier nicht vor.
 */
import { rundeAufCent } from '../../lib/dezimalZahl';
import { formatDecimalInput, validateDecimalInput } from '../../lib/numberInput';
import { alleInReihenfolge, baueBaum, nachfahren, ordnerKette, passtZurSuche, type Baum, type BaumOrdner } from '../../lib/ordnerBaum';

const MAX_PROZENT = 999.99;

/** Kennung der obersten Zeile (allgemeiner Aufschlag); alle anderen Zeilen heißen nach ihrer Ordner-ID. */
export const ALLE_ARTIKEL = 'alle';
export type ZeilenId = typeof ALLE_ARTIKEL | number;
/** `id` des Eingabefelds einer Zeile, um es anzuspringen. */
export const feldId = (id: ZeilenId) => `aufschlag-feld-${id}`;

export interface AufschlagKategorie { id: number; oberkategorieId: number | null; name: string; prozent: number | null }
export interface AufschlagUebersicht { allgemein: number | null; kategorien: AufschlagKategorie[] }
/** Nur Geänderte; `allgemein` fehlt, wenn er unverändert ist. */
export interface SpeicherAuftrag { allgemein?: { prozent: number | null }; kategorien: { id: number; prozent: number | null }[] }

export interface AufschlagOrdner extends BaumOrdner { prozent: number | null }
export type AufschlagBaum = Baum<AufschlagOrdner>;
/** Was der Nutzer getippt hat; Zeilen ohne Eintrag zeigen den gespeicherten Wert. */
export type Eingaben = Partial<Record<ZeilenId, string>>;

/**
 * - `eigen`: eigener Wert, `geerbt`: Wert von `von`, `keiner`: nirgends etwas eingestellt
 * - `ungueltig`: Eingabe falsch (`hinweis`), `offen`: die Eingabe bei `von` darüber ist falsch
 */
export type AufschlagArt = 'eigen' | 'geerbt' | 'keiner' | 'ungueltig' | 'offen';

export interface ZeilenStand {
    text: string;
    art: AufschlagArt;
    prozent: number | null;
    von: string | null;
    hinweis: string | null;
    geaendert: boolean;
    /** Ordner darunter (beliebig tief) mit eigenem Aufschlag: Sie gehen beim Ändern dieses Ordners nicht mit. */
    eigeneDarunter: number;
}

export interface Auswertung {
    zeilen: ReadonlyMap<ZeilenId, ZeilenStand>;
    /** In Anzeige-Reihenfolge, einschließlich ungültiger Eingaben. */
    geaendert: ZeilenId[];
    ungueltig: ZeilenId[];
    auftrag: SpeicherAuftrag;
}

export type Pruefung = { gueltig: true; wert: number | null } | { gueltig: false; hinweis: string };

export function pruefeAufschlag(text: string): Pruefung {
    // „12,“ steht kurz da, während jemand „12,5“ tippt, und heißt 12.
    const zahl = text.trim().replace(/(\d),$/, '$1');
    const pruefung = validateDecimalInput(zahl, { label: 'Aufschlag', min: 0, max: MAX_PROZENT });
    if (!pruefung.valid) return { gueltig: false, hinweis: `Trag eine Zahl von 0 bis ${formatDecimalInput(MAX_PROZENT)} ein.` };
    if (pruefung.value !== null && rundeAufCent(pruefung.value) !== pruefung.value) return { gueltig: false, hinweis: 'Höchstens zwei Stellen nach dem Komma.' };
    return { gueltig: true, wert: pruefung.value };
}

/** Was aus 100 € Einkauf wird. */
export const verkaufspreis = (prozent: number) => rundeAufCent(100 + prozent);

export const baueAufschlagBaum = (kategorien: readonly AufschlagKategorie[]): AufschlagBaum =>
    baueBaum(kategorien.map(({ id, oberkategorieId, name, prozent }) => ({ id, parentId: oberkategorieId, name, prozent })));

interface Quelle { id: ZeilenId; name: string; gespeichert: number | null; text: string; pruefung: Pruefung }

function leseQuelle(id: ZeilenId, name: string, gespeichert: number | null, eingaben: Eingaben): Quelle {
    const text = eingaben[id] ?? (gespeichert === null ? '' : formatDecimalInput(gespeichert));
    return { id, name, gespeichert, text, pruefung: pruefeAufschlag(text) };
}

const istGesetzt = (q: Quelle) => !q.pruefung.gueltig || q.pruefung.wert !== null;

/** `kette`: Quellen von der Zeile selbst nach oben bis „Alle Artikel“. */
function wirkung(kette: readonly Quelle[]): Pick<ZeilenStand, 'art' | 'prozent' | 'von' | 'hinweis'> {
    const [selbst] = kette;
    const quelle = kette.find(istGesetzt);
    if (!quelle) return { art: 'keiner', prozent: null, von: null, hinweis: null };
    const eigen = quelle === selbst;
    const von = eigen ? null : quelle.name;
    if (!quelle.pruefung.gueltig) return { art: eigen ? 'ungueltig' : 'offen', prozent: null, von, hinweis: eigen ? quelle.pruefung.hinweis : null };
    return { art: eigen ? 'eigen' : 'geerbt', prozent: quelle.pruefung.wert, von, hinweis: null };
}

/** Rechnet den ganzen Baum aus gespeicherten Werten und ungespeicherten Eingaben durch. */
export function werteAus(allgemein: number | null, baum: AufschlagBaum, eingaben: Eingaben): Auswertung {
    const alle = leseQuelle(ALLE_ARTIKEL, 'Alle Artikel', allgemein, eingaben);
    const quellen = new Map<ZeilenId, Quelle>([[ALLE_ARTIKEL, alle]]);
    for (const { ordner } of alleInReihenfolge(baum)) quellen.set(ordner.id, leseQuelle(ordner.id, ordner.name, ordner.prozent, eingaben));

    const eigeneDarunter = new Map<ZeilenId, number>();
    const zeilen = new Map<ZeilenId, ZeilenStand>();
    const geaendert: ZeilenId[] = [];
    const ungueltig: ZeilenId[] = [];
    const auftrag: SpeicherAuftrag = { kategorien: [] };

    for (const quelle of quellen.values()) {
        const { id, pruefung } = quelle;
        const kette = id === ALLE_ARTIKEL ? [alle] : [...ordnerKette(baum, id).reverse().map((o) => quellen.get(o.id) as Quelle), alle];
        const istGeaendert = !pruefung.gueltig || pruefung.wert !== quelle.gespeichert;
        zeilen.set(id, { text: quelle.text, ...wirkung(kette), geaendert: istGeaendert, eigeneDarunter: 0 });
        if (id !== ALLE_ARTIKEL && istGesetzt(quelle)) {
            for (const darueber of kette.slice(1, -1)) eigeneDarunter.set(darueber.id, (eigeneDarunter.get(darueber.id) ?? 0) + 1);
        }
        if (!istGeaendert) continue;
        geaendert.push(id);
        if (!pruefung.gueltig) ungueltig.push(id);
        else if (id === ALLE_ARTIKEL) auftrag.allgemein = { prozent: pruefung.wert };
        else auftrag.kategorien.push({ id, prozent: pruefung.wert });
    }
    for (const [id, anzahl] of eigeneDarunter) (zeilen.get(id) as ZeilenStand).eigeneDarunter = anzahl;
    return { zeilen, geaendert, ungueltig, auftrag };
}

/** Alle Ordner über den genannten Zeilen, ohne diese selbst (außer einer liegt über einem anderen). */
export function vorfahrenVon(baum: AufschlagBaum, ids: Iterable<ZeilenId>): Set<number> {
    const ergebnis = new Set<number>();
    for (const id of ids) {
        if (id === ALLE_ARTIKEL) continue;
        for (const o of ordnerKette(baum, id)) if (o.id !== id) ergebnis.add(o.id);
    }
    return ergebnis;
}

/** Beim Öffnen: Hauptordner zu, außer auf dem Weg zu einem gespeicherten eigenen Aufschlag. */
export function startAufgeklappt(baum: AufschlagBaum): Set<number> {
    return vorfahrenVon(baum, [...baum.byId.values()].filter((o) => o.prozent !== null).map((o) => o.id));
}

/** Treffer mit ihren Oberordnern (aufgeklappt) und Unterordnern (zum Aufklappen). */
export function sucheOrdner(baum: AufschlagBaum, suchtext: string): { sichtbar: Set<number>; aufgeklappt: Set<number> } {
    const treffer = [...baum.byId.values()].filter((o) => passtZurSuche(o.name, suchtext)).map((o) => o.id);
    const aufgeklappt = vorfahrenVon(baum, treffer);
    const sichtbar = new Set([...treffer, ...aufgeklappt]);
    for (const id of treffer) for (const unter of nachfahren(baum, id)) sichtbar.add(unter);
    return { sichtbar, aufgeklappt };
}
