import { useEffect, useRef, useState } from "react";
import { useToast } from "../../../components/ui/toast";
import { positionsSucheAktiv, trefferNachDokument, type PositionsTreffer } from "../../../lib/positionsTreffer";

/** So lange wartet die Positionssuche nach dem letzten Tastendruck. */
const POSITIONSSUCHE_VERZOEGERUNG_MS = 300;

const KEINE_POSITIONSTREFFER: ReadonlyMap<number, PositionsTreffer> = new Map();

/** Einmal je geöffnetem Reiter, wenn die Positionssuche nicht geht (Fehler, Netz weg, 401). */
export const POSITIONSSUCHE_FEHLER_TEXT = "Suche in Positionen gerade nicht möglich – Treffer nur nach Nummer und Betrag.";

/**
 * Positionssuche (Material, Charge, Abmessung …): ab 2 Zeichen, 300 ms nach dem
 * letzten Tastendruck. Eine noch laufende Anfrage wird abgebrochen (das ist kein
 * Fehler). Schlägt sie fehl, bleiben die Treffer aus dem Browser stehen, und ein
 * dezenter Hinweis sagt einmal, dass gerade nur nach Nummer und Betrag gesucht wird.
 */
export function usePositionssuche(lieferantId: number | string, suche: string): ReadonlyMap<number, PositionsTreffer> {
    const toast = useToast();
    // Treffer gehören immer zu genau einem Suchbegriff
    const [ergebnis, setErgebnis] = useState<{ suche: string; treffer: ReadonlyMap<number, PositionsTreffer> } | null>(null);
    // Fehler nur einmal melden – sonst käme bei jedem Tastendruck ein neuer Toast
    const fehlerGemeldet = useRef(false);

    useEffect(() => {
        if (!positionsSucheAktiv(suche)) return;
        const controller = new AbortController();
        const timer = window.setTimeout(() => {
            const url = `/api/lieferanten/${encodeURIComponent(String(lieferantId))}/dokumente/positionssuche?q=${encodeURIComponent(suche)}`;
            fetch(url, { signal: controller.signal })
                .then(res => (res.ok ? res.json() : Promise.reject(new Error(`Positionssuche: ${res.status}`))))
                .then(daten => {
                    if (!controller.signal.aborted) setErgebnis({ suche, treffer: trefferNachDokument(daten) });
                })
                .catch(() => {
                    if (controller.signal.aborted || fehlerGemeldet.current) return;
                    fehlerGemeldet.current = true;
                    toast.warning(POSITIONSSUCHE_FEHLER_TEXT);
                });
        }, POSITIONSSUCHE_VERZOEGERUNG_MS);
        return () => {
            window.clearTimeout(timer);
            controller.abort();
        };
    }, [suche, lieferantId, toast]);

    // Nur Treffer zum aktuellen Suchbegriff zählen – alte Antworten bleiben außen vor
    return positionsSucheAktiv(suche) && ergebnis?.suche === suche ? ergebnis.treffer : KEINE_POSITIONSTREFFER;
}
