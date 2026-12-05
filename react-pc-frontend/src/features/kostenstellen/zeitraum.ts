import { rundeAufCent } from '../../lib/dezimalZahl';

export const MONATSNAMEN = [
    'Januar', 'Februar', 'März', 'April', 'Mai', 'Juni',
    'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember',
];

export const MONATE_KURZ = ['Jan', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];

/** Monat 1 bis 12 als Name; leer bei allem anderen. */
export function monatsName(monat: number): string {
    return MONATSNAMEN[monat - 1] ?? '';
}

/** Jahre für die Auswahl: nächstes Jahr bis sechs Jahre zurück; ein älteres gewähltes Jahr hängt hinten an. */
export function jahrListe(aktuellesJahr: number, gewaehlt: number | null): number[] {
    const jahre: number[] = [];
    for (let jahr = aktuellesJahr + 1; jahr >= aktuellesJahr - 6; jahr -= 1) jahre.push(jahr);
    if (gewaehlt !== null && !jahre.includes(gewaehlt)) jahre.push(gewaehlt);
    return jahre.sort((a, b) => b - a);
}

/** Zeitraum in Worten für Sätze wie „Keine Buchungen in …“: „2026“, „März 2026“, „allen Jahren“. */
export function zeitraumText(jahr: number | null, monat: number | null): string {
    if (jahr === null) return 'allen Jahren';
    return monat === null ? String(jahr) : `${monatsName(monat)} ${jahr}`;
}

/**
 * Durchschnittliche Kosten je Monat für ein ganzes Jahr. Vergangene Jahre teilen durch zwölf,
 * das laufende durch die Monate bis heute (der laufende zählt mit). Für künftige Jahre gibt es keinen Wert.
 */
export function durchschnittJeMonat(summe: number, jahr: number, heute: Date): number | null {
    const laufendesJahr = heute.getFullYear();
    if (jahr > laufendesJahr) return null;
    const monate = jahr < laufendesJahr ? 12 : heute.getMonth() + 1;
    return rundeAufCent(summe / monate);
}
