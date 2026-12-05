import { useCallback } from 'react';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { kennzahlenUrl, type Kennzahlen } from './auswertungApi';

const LADE_FEHLER = 'Die Kostenstelle konnte nicht geladen werden.';
export const KOSTENSTELLE_FEHLT = 'Diese Kostenstelle gibt es nicht mehr.';

type Antwort = { art: 'gefunden'; kennzahlen: Kennzahlen } | { art: 'fehlt'; meldung: string };

async function ladeKennzahlen(url: string, signal: AbortSignal): Promise<Antwort> {
    let res: Response;
    try {
        res = await fetch(url, { signal });
    } catch {
        throw new Error(KEINE_VERBINDUNG);
    }
    // 404 ist kein Ladefehler: Die Seite zeigt dafür einen eigenen Zustand mit Link zurück.
    if (res.status === 404) return { art: 'fehlt', meldung: await leseFehlermeldung(res, KOSTENSTELLE_FEHLT) };
    if (!res.ok) throw new Error(await leseFehlermeldung(res, LADE_FEHLER));
    return { art: 'gefunden', kennzahlen: await res.json() as Kennzahlen };
}

/**
 * Kopf und Kennzahlen einer Kostenstelle für Jahr und Monat (`jahr = null`: „Alle Jahre“, dann nur der Kopf).
 * Beim Wechsel des Zeitraums bleiben die bisherigen Zahlen als `veraltet` stehen, bis die neuen da sind.
 */
export function useKostenstelleKennzahlen(kostenstelleId: number, jahr: number | null, monat: number | null, meldeFehler: (text: string) => void) {
    const url = kennzahlenUrl(kostenstelleId, jahr, monat);
    const lader = useCallback((signal: AbortSignal) => ladeKennzahlen(url, signal), [url]);
    const { daten, laedt, veraltet, fehler, neuLaden } = useGeladeneDaten(url, lader, meldeFehler, LADE_FEHLER);

    return {
        kennzahlen: daten?.art === 'gefunden' ? daten.kennzahlen : null,
        /** Meldung, wenn es die Kostenstelle nicht (mehr) gibt. */
        fehlt: daten?.art === 'fehlt' && !veraltet ? daten.meldung : null,
        laedt, veraltet, fehler, neuLaden,
    };
}
