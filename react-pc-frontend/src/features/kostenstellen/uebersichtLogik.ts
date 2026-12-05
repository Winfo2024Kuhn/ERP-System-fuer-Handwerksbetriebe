import { rundeAufCent } from '../../lib/dezimalZahl';
import { getTypKurz, getTypLabel, type KostenstelleAuswertung, type KostenstellenTyp } from './kostenstellenTypen';

/** Art-Filter der Übersicht: alle oder genau eine Art. */
export type ArtFilter = 'ALLE' | KostenstellenTyp;

/** Sortierung der Übersicht. */
export type UebersichtSortierung = 'KOSTEN' | 'ANSTIEG' | 'NAME';

/** Reihenfolge der Arten in der Filterleiste. */
export const ART_REIHENFOLGE: KostenstellenTyp[] = ['GEMEINKOSTEN', 'LAGER', 'PROJEKT', 'SONSTIG'];

export const UEBERSICHT_SORTIERUNGEN: { value: UebersichtSortierung; label: string }[] = [
    { value: 'KOSTEN', label: 'Höchste Kosten' },
    { value: 'ANSTIEG', label: 'Größter Anstieg' },
    { value: 'NAME', label: 'Name' },
];

const nachName = (a: KostenstelleAuswertung, b: KostenstelleAuswertung) =>
    a.bezeichnung.localeCompare(b.bezeichnung, 'de', { sensitivity: 'base' });

const anstieg = (k: KostenstelleAuswertung) => (k.summeDiesesJahr || 0) - (k.summeVorjahr || 0);

/** Sucht in Name, Beschreibung und Art. Die Liste ist klein und liegt vollständig vor. */
export function filtereNachSuche(liste: KostenstelleAuswertung[], suche: string): KostenstelleAuswertung[] {
    const begriff = suche.trim().toLowerCase();
    if (!begriff) return liste;
    return liste.filter(k =>
        k.bezeichnung.toLowerCase().includes(begriff)
        || (k.beschreibung ?? '').toLowerCase().includes(begriff)
        || getTypLabel(k.typ).toLowerCase().includes(begriff)
        || getTypKurz(k.typ).toLowerCase().includes(begriff));
}

/** Zähler für die Art-Chips: „Alle“ und jede Art, die in der Liste vorkommt. */
export function artZaehler(liste: KostenstelleAuswertung[]): { art: ArtFilter; anzahl: number }[] {
    const arten = ART_REIHENFOLGE
        .map(art => ({ art: art as ArtFilter, anzahl: liste.filter(k => k.typ === art).length }))
        .filter(z => z.anzahl > 0);
    return [{ art: 'ALLE', anzahl: liste.length }, ...arten];
}

export function filtereNachArt(liste: KostenstelleAuswertung[], art: ArtFilter): KostenstelleAuswertung[] {
    return art === 'ALLE' ? liste : liste.filter(k => k.typ === art);
}

/** Sortierte Kopie; bei Gleichstand entscheidet der Name. */
export function sortiere(liste: KostenstelleAuswertung[], sortierung: UebersichtSortierung): KostenstelleAuswertung[] {
    const kopie = [...liste];
    if (sortierung === 'NAME') return kopie.sort(nachName);
    if (sortierung === 'ANSTIEG') return kopie.sort((a, b) => anstieg(b) - anstieg(a) || nachName(a, b));
    return kopie.sort((a, b) => (b.summeDiesesJahr || 0) - (a.summeDiesesJahr || 0) || nachName(a, b));
}

/** Kosten und Vorjahr der Liste, auf Cent gerundet. */
export function summiere(liste: KostenstelleAuswertung[]): { summe: number; vorjahr: number } {
    return {
        summe: rundeAufCent(liste.reduce((s, k) => s + (k.summeDiesesJahr || 0), 0)),
        vorjahr: rundeAufCent(liste.reduce((s, k) => s + (k.summeVorjahr || 0), 0)),
    };
}

/** Anteil in Prozent (0 bis 100, gerundet) für die schmalen Anteil-Balken. */
export function anteilProzent(teil: number, gesamt: number): number {
    if (!(gesamt > 0) || !(teil > 0)) return 0;
    return Math.min(100, Math.round((teil / gesamt) * 100));
}
