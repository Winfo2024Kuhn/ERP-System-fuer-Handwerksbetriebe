/** Überschneidungen eines Tages finden und passend kürzen (rein, ohne React, mit Test). */
import { istAbwesenheitTyp, type Buchung } from './kalenderTypen';
import { parseZeit, verteileBuchung, zeitraumOhne, type Zeitraum } from './buchungZeiten';

export interface Ueberschneidung {
    frueher: Buchung;
    spaeter: Buchung;
    /** So viele Minuten sind doppelt gebucht. */
    minuten: number;
}

/** Eintrag, der beim Kürzen ganz verschwinden würde: Den muss der Nutzer selbst ändern. */
export interface Hindernis {
    art: 'in-pause' | 'zeitgleich' | 'ueberdeckt';
    buchung: Buchung;
    /** Der Eintrag, der ihn ganz überdeckt; fehlt, wenn es mehrere zusammen sind. */
    durch?: Buchung;
}

export interface Kuerzung {
    /** Alle Buchungen des Tages nach dem Kürzen, nach Beginn sortiert. */
    buchungen: Buchung[];
    /** Gespeicherte Buchungen, deren Uhrzeit sich geändert hat. */
    geaenderteIds: number[];
    /** Vorschau: was aus welchem Eintrag wird. */
    zeilen: { vorher: Buchung; teile: Buchung[] }[];
    /** Nicht leer = lässt sich nicht automatisch lösen. */
    hindernisse: Hindernis[];
}

interface Eintrag extends Zeitraum { buchung: Buchung }

const istPause = (e: Eintrag) => e.buchung.typ === 'PAUSE';
const ueberlappen = (a: Zeitraum, b: Zeitraum) => a.start < b.ende && b.start < a.ende;

/** Arbeitszeiten und Pausen mit gültigem Beginn und Ende, nach Beginn und dann Ende sortiert. */
function zeitEintraege(buchungen: Buchung[]): Eintrag[] {
    return buchungen
        .filter(b => !istAbwesenheitTyp(b.typ))
        .map(buchung => ({ buchung, start: parseZeit(buchung.startZeit), ende: parseZeit(buchung.endeZeit) }))
        .filter(e => e.start >= 0 && e.ende > e.start)
        .sort((a, b) => a.start - b.start || a.ende - b.ende);
}

/** Alle Paare, die sich mindestens eine Minute überlappen (Anschlusszeiten zählen nicht). */
export function findeUeberschneidungen(buchungen: Buchung[]): Ueberschneidung[] {
    const eintraege = zeitEintraege(buchungen);
    return eintraege.flatMap((a, i) => eintraege.slice(i + 1)
        .filter(b => ueberlappen(a, b))
        .map(b => ({ frueher: a.buchung, spaeter: b.buchung, minuten: Math.min(a.ende, b.ende) - b.start })));
}

/**
 * Behält `a` die gemeinsame Zeit gegenüber `b`? Pausen gehen vor Arbeit. Sonst gewinnt der
 * spätere Beginn und bei gleichem Beginn der kürzere Eintrag.
 */
function gehtVor(a: Eintrag, b: Eintrag): boolean {
    if (istPause(a) !== istPause(b)) return istPause(a);
    return a.start !== b.start ? a.start > b.start : a.ende < b.ende;
}

const zeitgleich = (a: Eintrag, b: Eintrag) => istPause(a) === istPause(b) && a.start === b.start && a.ende === b.ende;

function hindernisFuer(eintrag: Eintrag, vorrang: Eintrag[]): Hindernis {
    const durch = vorrang.find(v => v.start <= eintrag.start && v.ende >= eintrag.ende);
    if (!durch) return { art: 'ueberdeckt', buchung: eintrag.buchung };
    return { art: istPause(durch) && !istPause(eintrag) ? 'in-pause' : 'ueberdeckt', buchung: eintrag.buchung, durch: durch.buchung };
}

/**
 * Passt die Uhrzeiten so an, dass jede Minute nur einmal gebucht ist. Jeder Eintrag gibt die
 * Zeit ab, die einem Eintrag mit Vorrang gehört; gerechnet wird immer mit den Ausgangszeiten,
 * deshalb hängt das Ergebnis nicht von der Reihenfolge ab. Gelöscht wird nie etwas.
 */
export function kuerzePassend(buchungen: Buchung[]): Kuerzung {
    const eintraege = zeitEintraege(buchungen);
    const hindernisse: Hindernis[] = [];
    const zeilen: Kuerzung['zeilen'] = [];

    eintraege.forEach((eintrag, index) => {
        const doppelt = eintraege.slice(0, index).find(e => zeitgleich(e, eintrag));
        if (doppelt) { hindernisse.push({ art: 'zeitgleich', buchung: eintrag.buchung, durch: doppelt.buchung }); return; }
        const vorrang = eintraege.filter(e => e !== eintrag && ueberlappen(e, eintrag) && gehtVor(e, eintrag));
        if (vorrang.length === 0) return;
        const teile = vorrang.reduce<Zeitraum[]>((rest, v) => rest.flatMap(teil => zeitraumOhne(teil, v)), [eintrag]);
        if (teile.length === 0) hindernisse.push(hindernisFuer(eintrag, vorrang));
        else zeilen.push({ vorher: eintrag.buchung, teile: verteileBuchung(eintrag.buchung, eintrag, teile) });
    });

    const ersetzt = new Map(zeilen.map(zeile => [zeile.vorher, zeile.teile]));
    return {
        buchungen: buchungen.flatMap(b => ersetzt.get(b) ?? [b]).sort((a, b) => parseZeit(a.startZeit) - parseZeit(b.startZeit)),
        geaenderteIds: zeilen.map(zeile => zeile.vorher.id).filter(id => id > 0),
        zeilen,
        hindernisse,
    };
}
