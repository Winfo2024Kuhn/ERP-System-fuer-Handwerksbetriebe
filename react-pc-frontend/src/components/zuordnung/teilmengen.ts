/**
 * Eine Rechnungsposition nach Menge auf mehrere Ziele verteilen. Gerechnet wird ganzzahlig in
 * Tausendsteln, damit 0,1 + 0,2 genau 0,3 ergibt. Die Beträge rechnet der Server.
 */
import { formatMenge, istWare, zielSchluessel, type Aufteilungen, type DokumentPosition, type ZielSchluessel } from './positionen';

const TAUSEND = 1000;
/** Bis 999.999.999,999: weit über jeder Rechnung und noch genau als Ganzzahl. */
const EINGABE = /^\d{1,9}(?:,\d{1,3})?$/;

/** Gespeicherte Teilmenge einer Position für ein Ziel. */
export interface TeilMenge {
    ziel: ZielSchluessel;
    menge: number;
}

/** Zeile im Dialog: die Menge ist noch getippter Text. */
export interface TeilMengeEntwurf {
    ziel: ZielSchluessel;
    menge: string;
}

/** „2,5“ → 2500; `null` bei leerer oder ungültiger Eingabe und mehr als drei Nachkommastellen. */
export function mengeInTausendsteln(eingabe: string): number | null {
    const text = eingabe.trim();
    if (!EINGABE.test(text)) return null;
    const [ganz, bruch = ''] = text.split(',');
    return Number(ganz) * TAUSEND + Number(bruch.padEnd(3, '0'));
}

export const tausendstelAlsZahl = (tausendstel: number): number => tausendstel / TAUSEND;

/** Ohne Vorzeichen: Eine Gutschrift nennt ihre Mengen oft mit Minus, verteilt wird wie auf dem Server ohne. */
const alsTausendstel = (menge: number) => Math.round(Math.abs(menge) * TAUSEND);

const mitEinheit = (tausendstel: number, einheit: string | null) => [formatMenge(tausendstelAlsZahl(tausendstel)), einheit].filter(Boolean).join(' ');

/** Was von der Menge noch nicht verteilt ist, in Tausendsteln (negativ = zu viel). */
function restInTausendsteln(menge: number, eingaben: string[]): number {
    return alsTausendstel(menge) - eingaben.reduce((summe, e) => summe + (mengeInTausendsteln(e) ?? 0), 0);
}

export function restText(menge: number, einheit: string | null, eingaben: string[]): string {
    const rest = restInTausendsteln(menge, eingaben);
    if (rest === 0) return 'alles verteilt';
    return rest > 0 ? `noch ${mitEinheit(rest, einheit)} offen` : `${mitEinheit(-rest, einheit)} zu viel`;
}

/** Warum sich eine Position nicht aufteilen lässt, sonst `null`. */
export function teilbarGrund(menge: number | null): string | null {
    if (!menge) return 'Ohne Menge lässt sich die Position nicht aufteilen.';
    return Math.abs(Math.abs(menge) * TAUSEND - alsTausendstel(menge)) > 1e-6
        ? 'Die Menge hat mehr als drei Stellen nach dem Komma und lässt sich nicht aufteilen.'
        : null;
}

/** Warum die Aufteilung noch nicht übernommen werden kann, sonst `null`. */
export function aufteilungSperrgrund(menge: number, einheit: string | null, zeilen: TeilMengeEntwurf[]): string | null {
    if (zeilen.length < 2) return 'Wähl mindestens zwei Ziele.';
    if (zeilen.some(z => !z.ziel)) return 'Wähl für jede Zeile ein Projekt oder eine Kostenstelle.';
    if (new Set(zeilen.map(z => z.ziel)).size < zeilen.length) return 'Jedes Projekt und jede Kostenstelle darf nur einmal vorkommen.';
    if (zeilen.some(z => !mengeInTausendsteln(z.menge))) return 'Trag für jede Zeile eine Menge über 0 ein, höchstens drei Stellen nach dem Komma.';
    const mengen = zeilen.map(z => z.menge);
    if (restInTausendsteln(menge, mengen) === 0) return null;
    return `Die Teilmengen müssen zusammen ${mitEinheit(alsTausendstel(menge), einheit)} ergeben: ${restText(menge, einheit, mengen)}.`;
}

/** Gespeicherte Aufteilungen, wie sie beim Laden an den Positionen hängen. */
export function aufteilungenAusPositionen(positionen: DokumentPosition[]): Aufteilungen {
    return Object.fromEntries(positionen
        .filter(p => istWare(p) && (p.aufteilung?.length ?? 0) > 1)
        .map(p => [p.id, p.aufteilung!.map(t => ({ ziel: zielSchluessel(t), menge: t.menge }))]));
}

/** Wie viele Positionen ganz oder zum Teil an jedem Ziel hängen. */
export function anzahlJeZiel(zuweisungen: Record<number, ZielSchluessel>, aufteilungen: Aufteilungen): Map<ZielSchluessel, number> {
    const anzahl = new Map<ZielSchluessel, number>();
    for (const ziel of [...Object.values(zuweisungen), ...Object.values(aufteilungen).flat().map(t => t.ziel)]) anzahl.set(ziel, (anzahl.get(ziel) ?? 0) + 1);
    return anzahl;
}
