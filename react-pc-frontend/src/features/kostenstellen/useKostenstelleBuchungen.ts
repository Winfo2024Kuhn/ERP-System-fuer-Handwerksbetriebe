import { useCallback, useState } from 'react';
import { apiJson } from '../../lib/apiFehler';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { buchungenUrl, type Buchung, type BuchungenSeite } from './auswertungApi';
import type { DetailFilter } from './adresse';

const LADE_FEHLER = 'Die Buchungen konnten nicht geladen werden.';
const eintragSchluessel = (buchung: Buchung) => buchung.schluessel;

/**
 * Buchungen einer Kostenstelle, seitenweise („Mehr laden“). Suche, Filter und Sortierung macht der Server;
 * ändert sich etwas davon, beginnt die Liste leer bei Seite 1 und späte Antworten werden verworfen.
 * `gesamt`, `summe` und `lieferantName` gelten für alle Treffer des Filters, nicht nur für die geladenen Zeilen.
 */
export function useKostenstelleBuchungen(kostenstelleId: number, filter: DetailFilter, meldeFehler: (text: string) => void) {
    // Die Adresse der ersten Seite ist der Schlüssel: Eine Suche unter zwei Zeichen ändert sie nicht.
    const schluessel = buchungenUrl(kostenstelleId, filter, 0);
    const [zusatz, setZusatz] = useState<{ schluessel: string; summe: number; lieferantName: string | null } | null>(null);

    const lader = useCallback((seite: number, signal: AbortSignal) =>
        apiJson<BuchungenSeite>(buchungenUrl(kostenstelleId, filter, seite), { signal }, LADE_FEHLER).then((antwort) => {
            if (!signal.aborted) setZusatz({ schluessel, summe: antwort.summe, lieferantName: antwort.lieferantName ?? null });
            return { eintraege: antwort.eintraege, gesamt: antwort.gesamt };
        }), [kostenstelleId, filter, schluessel]);

    const liste = useNachladeListe<Buchung>(schluessel, lader, meldeFehler, eintragSchluessel);
    const passend = zusatz?.schluessel === schluessel ? zusatz : null;

    return { ...liste, summe: passend?.summe ?? 0, lieferantName: passend?.lieferantName ?? null };
}
