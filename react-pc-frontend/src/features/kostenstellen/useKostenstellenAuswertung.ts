import { useCallback } from 'react';
import { apiJson } from '../../lib/apiFehler';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import type { Kostenstelle, KostenstelleAuswertung } from './kostenstellenTypen';

const LADE_FEHLER = 'Die Kostenstellen konnten nicht geladen werden.';
const GELOESCHTE_FEHLER = 'Die gelöschten Kostenstellen konnten nicht geladen werden.';

function auswertungUrl(jahr: number, monat: number | null): string {
    const params = new URLSearchParams({ jahr: String(jahr) });
    if (monat !== null) params.set('monat', String(monat));
    return `/api/bestellungen-uebersicht/kostenstellen/auswertung?${params.toString()}`;
}

/**
 * Alle Kostenstellen mit ihren Kosten im Zeitraum. Lädt bei geändertem Jahr oder Monat selbst neu
 * und verwirft späte Antworten. Die Liste ist klein und kommt vollständig; gefiltert wird im Browser.
 */
export function useKostenstellenAuswertung(jahr: number, monat: number | null, meldeFehler: (text: string) => void) {
    const url = auswertungUrl(jahr, monat);
    const lader = useCallback((signal: AbortSignal) => apiJson<KostenstelleAuswertung[]>(url, { signal }, LADE_FEHLER), [url]);
    const { daten, laedt, veraltet, fehler, neuLaden } = useGeladeneDaten(url, lader, meldeFehler, LADE_FEHLER);
    const zeigtPlatzhalter = laedt && (daten === null || veraltet);

    return {
        kostenstellen: daten !== null && !veraltet ? daten : [],
        /** Erstes Laden oder neuer Zeitraum: Platzhalter statt alter Zahlen. */
        zeigtPlatzhalter,
        /** Fehler-Zustand nur, wenn nichts Passendes angezeigt werden kann. */
        fehler: fehler !== null && (daten === null || veraltet) ? fehler : null,
        neuLaden,
    };
}

/** Gelöschte Kostenstellen; der Server gibt sie nur mit dem Recht „Kostenstellen verwalten“ heraus. */
export function useGeloeschteKostenstellen(darfVerwalten: boolean, meldeFehler: (text: string) => void) {
    const lader = useCallback((signal: AbortSignal) =>
        apiJson<Kostenstelle[]>('/api/firma/kostenstellen/geloescht', { signal }, GELOESCHTE_FEHLER), []);
    const { daten, neuLaden } = useGeladeneDaten(darfVerwalten ? 'geloescht' : null, lader, meldeFehler, GELOESCHTE_FEHLER);
    return { geloeschte: daten ?? [], neuLaden };
}
