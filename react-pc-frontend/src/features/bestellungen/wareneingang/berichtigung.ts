import { formatDecimalInput, validateDecimalInput } from '../../../lib/numberInput';
import { rundeMenge } from './menge';
import { MANGEL_TEXT, mengeText } from './stand';
import type { Mangel, NachweisPosition, PositionsBerichtigung } from './wareneingangTypen';

/** Regeln beim Berichtigen einer Kontrolle, ohne Oberfläche. */

export const MAX_TEXT = 500;
const MAX_MENGE = 1_000_000;

/** Was in den Feldern einer Position steht. Die Menge ist Text, wie getippt. */
export interface PositionsEingabe {
    angekommen: string;
    mangel: Mangel | null;
    bemerkung: string;
}
export type Feld = keyof PositionsEingabe;

/**
 * Nur die Felder, die der Nutzer selbst geändert hat, je mit dem Wert, der dabei gespeichert war. Alles andere kommt
 * immer aus dem neuesten Stand vom Server. So geht nichts verloren, was jemand anders inzwischen berichtigt hat.
 */
export type Beruehrt = { [F in Feld]?: { wert: PositionsEingabe[F]; vorher: NachweisPosition[F] } };

/** Je Positions-Id. Was fehlt, ist unverändert. */
export type Eingaben = Record<number, Beruehrt>;
export type EingabeFehler = Partial<Record<'angekommen' | 'bemerkung', string>>;

const menge = (text: string) => validateDecimalInput(text, { label: 'Menge', min: 0, max: MAX_MENGE });
const alsMenge = (text: string) => {
    const ergebnis = menge(text);
    return ergebnis.valid ? ergebnis.value : null;
};

const gespeichert = (p: NachweisPosition): PositionsEingabe => ({
    angekommen: p.angekommen === null ? '' : formatDecimalInput(p.angekommen), mangel: p.mangel, bemerkung: p.bemerkung ?? '',
});

/** Steht im Feld dasselbe wie gespeichert? Eine unfertige Zahl ist nie dasselbe. */
function gleich(feld: Feld, wert: string | null, stand: NachweisPosition[Feld]): boolean {
    if (feld === 'mangel') return wert === stand;
    if (feld === 'bemerkung') return (wert?.trim() || null) === ((stand as string | null)?.trim() || null);
    const zahl = menge(wert ?? '');
    return zahl.valid && zahl.value === stand;
}

/** „Menge falsch“ nach dem Vergleich mit Lieferschein und Bestellung. Ein anderer Mangel bleibt stehen. */
function mangelZu(p: NachweisPosition, text: string): Mangel | null {
    const ist = alsMenge(text);
    if (ist === null || ist === p.angekommen || p.lautLieferschein === null || (p.mangel !== null && p.mangel !== 'MENGE_FALSCH')) return p.mangel;
    const wieBestellt = p.bestellt !== null && p.schonGeliefert !== null && p.bestelltEinheit === p.einheit && rundeMenge(p.schonGeliefert + ist) === p.bestellt;
    return ist === p.lautLieferschein || wieBestellt ? null : 'MENGE_FALSCH';
}

/** Was gerade in den Feldern steht: der Stand vom Server, darüber die eigenen Änderungen. */
export function wirksam(p: NachweisPosition, { angekommen, mangel, bemerkung }: Beruehrt = {}): PositionsEingabe {
    const stand = gespeichert(p);
    return {
        angekommen: angekommen ? angekommen.wert : stand.angekommen,
        mangel: mangel ? mangel.wert : angekommen ? mangelZu(p, angekommen.wert) : stand.mangel,
        bemerkung: bemerkung ? bemerkung.wert : stand.bemerkung,
    };
}

/** Merkt sich eine Änderung. Wer auf den gespeicherten Wert zurückgeht, hat das Feld nicht geändert. */
export function setzeFeld<F extends Feld>(p: NachweisPosition, bisher: Beruehrt, feld: F, wert: PositionsEingabe[F]): Beruehrt {
    const neu: Beruehrt = { ...bisher };
    // Eine neue Menge entscheidet wieder selbst über „Menge falsch“, ein anderer Mangel bleibt
    if (feld === 'angekommen' && (neu.mangel?.wert === null || neu.mangel?.wert === 'MENGE_FALSCH')) delete neu.mangel;
    if (feld !== 'mangel' && gleich(feld, wert, p[feld])) delete neu[feld];
    // Beim Mangel zählt die eigene Wahl auch gegen den Vorschlag aus der neuen Menge
    else if (feld === 'mangel' && wert === wirksam(p, { ...neu, mangel: undefined }).mangel) delete neu.mangel;
    else Object.assign(neu, { [feld]: { wert, vorher: bisher[feld] ? bisher[feld].vorher : p[feld] } });
    return neu;
}

/** Eigene Änderung an einem Feld fallen lassen, dann gilt wieder der Stand vom Server. */
export function ohneFeld(bisher: Beruehrt, feld: Feld): Beruehrt {
    const neu = { ...bisher };
    delete neu[feld];
    return neu;
}

export function pruefe(eingabe: PositionsEingabe): EingabeFehler {
    const fehler: EingabeFehler = {};
    const angekommen = menge(eingabe.angekommen);
    if (!angekommen.valid) fehler.angekommen = angekommen.message;
    else if (angekommen.value === null && eingabe.mangel === 'MENGE_FALSCH') fehler.angekommen = 'Trag ein, wie viel angekommen ist.';
    if (eingabe.bemerkung.trim().length > MAX_TEXT) fehler.bemerkung = `Höchstens ${MAX_TEXT} Zeichen.`;
    return fehler;
}

const mitId = (positionen: NachweisPosition[]) => positionen.filter((p): p is NachweisPosition & { id: number } => p.id !== null);

/** Nur was sich gegenüber dem gespeicherten Stand wirklich geändert hat. */
export function geaenderte(positionen: NachweisPosition[], eingaben: Eingaben): PositionsBerichtigung[] {
    return mitId(positionen).flatMap(p => {
        if (!eingaben[p.id]) return [];
        const eingabe = wirksam(p, eingaben[p.id]);
        if ((['angekommen', 'mangel', 'bemerkung'] as const).every(feld => gleich(feld, eingabe[feld], p[feld]))) return [];
        return [{ id: p.id, angekommen: alsMenge(eingabe.angekommen), mangel: eingabe.mangel, bemerkung: eingabe.bemerkung.trim() || null }];
    });
}

/** Ein Feld, das der Nutzer und inzwischen auch jemand anders geändert hat. */
export interface Konflikt {
    id: number;
    feld: Feld;
    text: string;
}

const FELD_NAME: Record<Feld, string> = { angekommen: 'Angekommen', mangel: 'Mangel', bemerkung: 'Bemerkung' };

function alsText(feld: Feld, wert: string | number | null, einheit: string | null): string {
    if (feld === 'mangel') return `„${wert === null ? 'Kein Mangel' : MANGEL_TEXT[wert as Mangel]}“`;
    if (wert === null || wert === '') return 'leer';
    return typeof wert === 'number' ? mengeText(wert, einheit) : `„${wert}“`;
}

/** Wo die eigene Eingabe beim Speichern den neueren Wert eines Kollegen ersetzen würde. */
export function konflikte(positionen: NachweisPosition[], eingaben: Eingaben): Konflikt[] {
    return mitId(positionen).flatMap(p => (['angekommen', 'mangel', 'bemerkung'] as const).flatMap(feld => {
        const eigen = eingaben[p.id]?.[feld];
        if (!eigen || eigen.vorher === p[feld] || gleich(feld, eigen.wert, p[feld])) return [];
        const deins = feld === 'angekommen' ? alsMenge(eigen.wert ?? '') ?? eigen.wert : eigen.wert;
        return [{ id: p.id, feld, text: `${p.bezeichnung}, ${FELD_NAME[feld]}: jetzt ${alsText(feld, p[feld], p.einheit)}, deine Eingabe ${alsText(feld, deins, p.einheit)}.` }];
    }));
}

/** Was das Speichern mit der Reklamation macht. `null`, wenn sich daran nichts ändert oder es hier nicht zu wissen ist. */
export function berichtigungsFolge(positionen: NachweisPosition[], eingaben: Eingaben, reklamationOffen: boolean, nurTeil: boolean): string | null {
    if (nurTeil) return null;
    const nachher = new Map(geaenderte(positionen, eingaben).map(a => [a.id, a]));
    const danach = (p: NachweisPosition) => (p.id !== null && nachher.get(p.id)) || p;
    const neuerMangel = positionen.some(p => p.mangel === null && danach(p).mangel !== null);
    // Ein geklärter Mangel zählt wieder als offen, wenn sich Menge oder Art ändert, bei einer anderen Bemerkung nicht
    const wiederOffen = positionen.some(p => p.mangel !== null && !p.mangelOffen && danach(p).mangel !== null && (danach(p).mangel !== p.mangel || danach(p).angekommen !== p.angekommen));
    if (reklamationOffen) {
        if (neuerMangel) return 'Der neue Mangel kommt in die offene Reklamation.';
        if (wiederOffen) return 'Der geänderte Mangel kommt in die offene Reklamation.';
        const offene = positionen.filter(p => p.mangelOffen);
        return offene.length > 0 && offene.every(p => danach(p).mangel === null) ? 'Damit ist kein offener Mangel mehr übrig. Die Reklamation wird storniert.' : null;
    }
    if (!neuerMangel && !wiederOffen) return null;
    const hatteMangel = positionen.some(p => p.mangel !== null);
    return `Es entsteht eine ${hatteMangel ? 'neue ' : ''}Reklamation. An den Lieferanten geht dabei nichts raus.`;
}
