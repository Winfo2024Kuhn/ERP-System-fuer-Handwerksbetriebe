/**
 * Anzeigemodell des PC-Kalenders (ohne React, einzeln testbar): Abwesenheitstage
 * werden zu durchgehenden Balken, Balken werden je Wochenzeile auf Spuren verteilt,
 * Termine je Tag sortiert, und die Legende blendet Arten aus.
 * Zeit- und Datumsrechnung steht in `kalenderZeit.ts`.
 */
import { KALENDER_ARTEN, abwesenheitsArt, terminArt, terminFarbe, type KalenderArt } from './kalenderArten';
import type { AbwesenheitBlock, DetailEintrag, Feiertag, Geburtstag, TeamAbwesenheit, Termin } from './kalenderTypen';
import { sortiereTermine, zeitInMinuten, zeitraumText } from './kalenderZeit';

/** Höchstens so viele Zeilen (Balken + Termine) stehen in einer Zelle der Monatsansicht. */
export const ZEILEN_JE_MONATSTAG = 3;
/** Höchstens so viele Balkenspuren zeigt eine Monatswoche, damit Termine Platz behalten. */
export const BALKENSPUREN_IM_MONAT = 2;

/**
 * Fasst die Abwesenheitstage derselben Person mit gleichem Typ und gleichem
 * Zeitraum (`zeitraumVon`/`zeitraumBis` vom Server) zu einem Block zusammen.
 * Fehlt der Zeitraum (älterer Server), ist jeder Tag ein eigener Block.
 */
export function bildeAbwesenheitsBloecke(tage: TeamAbwesenheit[]): AbwesenheitBlock[] {
    const bloecke = new Map<string, AbwesenheitBlock>();
    for (const t of tage) {
        const art = abwesenheitsArt(t.typ);
        const von = t.zeitraumVon || t.datum;
        const bis = t.zeitraumBis || t.datum;
        const key = `${t.mitarbeiterId}|${t.mitarbeiterName}|${art}|${von}|${bis}`;
        const vorhanden = bloecke.get(key);
        if (vorhanden) {
            if (!t.tageImBlock) vorhanden.tage += 1;
            continue;
        }
        bloecke.set(key, {
            key, art, von, bis,
            mitarbeiterId: t.mitarbeiterId,
            mitarbeiterName: t.mitarbeiterName,
            tage: t.tageImBlock || 1,
            urlaubsantragId: t.urlaubsantragId ?? null,
            antragStatus: t.antragStatus ?? null,
            notiz: art === 'ABWESEND' ? null : t.notiz ?? null,
        });
    }
    return [...bloecke.values()];
}

/** Etwas, das über einen oder mehrere ganze Tage läuft. */
export interface Spanne {
    key: string;
    von: string;
    bis: string;
}

/** Ein Stück Balken innerhalb einer Zeile aus aufeinanderfolgenden Tagen. */
export interface BalkenSegment<T extends Spanne = Spanne> {
    eintrag: T;
    /** Erste Spalte in der Zeile, ab 0. */
    startSpalte: number;
    /** Anzahl Spalten, die der Balken in dieser Zeile belegt. */
    spannweite: number;
    /** Beginnt der Balken in dieser Zeile (runde Ecke links)? */
    beginntHier: boolean;
    /** Endet der Balken in dieser Zeile (runde Ecke rechts)? */
    endetHier: boolean;
    /** Spur (Zeile) innerhalb der Wochenzeile, ab 0. */
    spur: number;
}

/**
 * Schneidet Spannen auf eine Zeile aus aufeinanderfolgenden Tagen zu und
 * verteilt sie auf Spuren: Früheres zuerst, bei gleichem Beginn das Längere;
 * jede Spanne nimmt die erste Spur, die an ihrem Beginn frei ist.
 */
export function segmenteDerWoche<T extends Spanne>(eintraege: T[], tage: string[]): BalkenSegment<T>[] {
    if (tage.length === 0) return [];
    const erster = tage[0];
    const letzter = tage[tage.length - 1];
    const sortiert = eintraege
        .filter(e => e.von <= letzter && e.bis >= erster)
        .sort((a, b) => a.von.localeCompare(b.von) || b.bis.localeCompare(a.bis) || a.key.localeCompare(b.key));
    const spurEnden: number[] = [];
    return sortiert.map(eintrag => {
        const startSpalte = tage.indexOf(eintrag.von < erster ? erster : eintrag.von);
        const endSpalte = tage.indexOf(eintrag.bis > letzter ? letzter : eintrag.bis);
        let spur = spurEnden.findIndex(ende => ende < startSpalte);
        if (spur === -1) spur = spurEnden.length;
        spurEnden[spur] = endSpalte;
        return {
            eintrag, startSpalte, spur,
            spannweite: endSpalte - startSpalte + 1,
            beginntHier: eintrag.von >= erster,
            endetHier: eintrag.bis <= letzter,
        };
    });
}

/** Termine je Tag (`YYYY-MM-DD`), ganztägige zuerst, dann nach Uhrzeit. */
export function termineJeTag(termine: Termin[]): Map<string, Termin[]> {
    const karte = new Map<string, Termin[]>();
    for (const t of termine) karte.set(t.datum, [...(karte.get(t.datum) ?? []), t]);
    for (const [datum, liste] of karte) karte.set(datum, sortiereTermine(liste));
    return karte;
}

/** Termin oder Rückmelde-Termin einer Website-Anfrage, so wie ihn das Seitenpanel öffnet. */
export function terminDetail(termin: Termin): DetailEintrag {
    return { art: terminArt(termin), termin };
}

/**
 * Was je Tag als Chip in der Monatsansicht steht: zuerst die Geburtstage,
 * dann die Termine (ganztägige zuerst, dann nach Uhrzeit).
 */
export function tagesEintraege(inhalt: KalenderInhalt): Map<string, DetailEintrag[]> {
    const karte = new Map<string, DetailEintrag[]>();
    for (const g of inhalt.geburtstage) karte.set(g.datum, [...(karte.get(g.datum) ?? []), { art: 'GEBURTSTAG', geburtstag: g }]);
    for (const [datum, liste] of termineJeTag(inhalt.termine)) karte.set(datum, [...(karte.get(datum) ?? []), ...liste.map(terminDetail)]);
    return karte;
}

export interface MonatsTag<T = Termin> {
    datum: string;
    /** Einträge, die in die Zelle passen. */
    termine: T[];
    /** Was nicht mehr passt (Termine und verdeckte Balken), für „+n weitere“. */
    weitere: number;
}

export interface MonatsWocheModell<T = Termin> {
    segmente: BalkenSegment<AbwesenheitBlock>[];
    /** Anzahl Balkenspuren, die die Woche tatsächlich zeigt. */
    sichtbareSpuren: number;
    tage: MonatsTag<T>[];
}

/**
 * Was eine Wochenzeile der Monatsansicht zeigt: bis zu zwei Balkenspuren,
 * darunter so viele Termine, wie in die Zelle passen (mindestens einer).
 */
export function monatsWoche<T>(tage: string[], bloecke: AbwesenheitBlock[], termine: Map<string, T[]>): MonatsWocheModell<T> {
    const segmente = segmenteDerWoche(bloecke, tage);
    const spuren = segmente.reduce((max, s) => Math.max(max, s.spur + 1), 0);
    const sichtbareSpuren = Math.min(spuren, BALKENSPUREN_IM_MONAT);
    const terminPlaetze = Math.max(1, ZEILEN_JE_MONATSTAG - sichtbareSpuren);
    return {
        segmente,
        sichtbareSpuren,
        tage: tage.map((datum, spalte) => {
            const alle = termine.get(datum) ?? [];
            const sichtbar = alle.slice(0, terminPlaetze);
            const versteckteBalken = segmente.filter(s =>
                s.spur >= sichtbareSpuren && s.startSpalte <= spalte && spalte < s.startSpalte + s.spannweite).length;
            return { datum, termine: sichtbar, weitere: alle.length - sichtbar.length + versteckteBalken };
        }),
    };
}

export interface KalenderInhalt {
    /** Termine und Rückmelde-Termine zu Website-Anfragen (`art`). */
    termine: Termin[];
    bloecke: AbwesenheitBlock[];
    feiertage: Feiertag[];
    geburtstage: Geburtstag[];
}

/** Lässt alles weg, dessen Art in der Legende ausgeblendet ist. */
export function filtereNachArten(inhalt: KalenderInhalt, ausgeblendet: ReadonlySet<KalenderArt>): KalenderInhalt {
    return {
        termine: inhalt.termine.filter(t => !ausgeblendet.has(terminArt(t))),
        bloecke: inhalt.bloecke.filter(b => !ausgeblendet.has(b.art)),
        feiertage: ausgeblendet.has('FEIERTAG') ? [] : inhalt.feiertage,
        geburtstage: ausgeblendet.has('GEBURTSTAG') ? [] : inhalt.geburtstage,
    };
}

/** Termin ohne Uhrzeit (ganztägig oder ohne Beginn) gehört in die Ganztags-Leiste. */
export const istGanztaegig = (t: Termin) => t.ganztaegig || zeitInMinuten(t.startZeit) === null;

/** Termine, die im Stundenraster stehen. */
export const zeitTermine = (termine: Termin[]) => termine.filter(t => !istGanztaegig(t));

/** Ein Balken in der Ganztags-Leiste von Woche und Tag. */
export interface GanztagEintrag extends Spanne {
    detail: DetailEintrag;
    farbe: string;
    /** Sichtbarer Text im Balken. */
    text: string;
    /** Name für Screenreader und Tooltip: Text, Art, Zeitraum (und „erledigt“). */
    beschriftung: string;
    /** Erledigter Rückmelde-Termin: durchgestrichen und blass. */
    erledigt: boolean;
}

function ganztag(key: string, von: string, bis: string, detail: DetailEintrag, farbe: string, text: string, erledigt = false): GanztagEintrag {
    const beschriftung = `${text}, ${KALENDER_ARTEN[detail.art].bezeichnung}, ${zeitraumText(von, bis)}${erledigt ? ', erledigt' : ''}`;
    return { key, von, bis, detail, farbe, text, beschriftung, erledigt };
}

/** Schlüssel eines Geburtstags: Datum, Art und die ID der Person (mehrere am selben Tag möglich). */
const geburtstagSchluessel = (g: Geburtstag, i: number) =>
    `g-${g.datum}-${g.art}-${g.mitarbeiterId ?? g.kundeId ?? g.lieferantId ?? 'x'}-${i}`;

/** Abwesenheiten, Feiertage, Geburtstage und ganztägige Termine als Balken für die Ganztags-Leiste. */
export function ganztagsEintraege(inhalt: KalenderInhalt): GanztagEintrag[] {
    return [
        ...inhalt.bloecke.map(b => ganztag(`a-${b.key}`, b.von, b.bis, { art: b.art, block: b }, KALENDER_ARTEN[b.art].farbe, b.mitarbeiterName)),
        ...inhalt.feiertage.map((f, i) => ganztag(`f-${f.datum}-${i}`, f.datum, f.datum, { art: 'FEIERTAG', feiertag: f }, KALENDER_ARTEN.FEIERTAG.farbe, f.bezeichnung)),
        ...inhalt.geburtstage.map((g, i) => ganztag(geburtstagSchluessel(g, i), g.datum, g.datum, { art: 'GEBURTSTAG', geburtstag: g }, KALENDER_ARTEN.GEBURTSTAG.farbe, g.name)),
        ...inhalt.termine.filter(istGanztaegig).map(t => ganztag(`t-${t.id}`, t.datum, t.datum, terminDetail(t), terminFarbe(t), t.titel, istErledigt(t))),
    ];
}

/** Rückmelde-Termin, der als erledigt markiert ist. */
export const istErledigt = (t: Termin) => terminArt(t) === 'ANFRAGE_FRIST' && !!t.erledigtAm;
