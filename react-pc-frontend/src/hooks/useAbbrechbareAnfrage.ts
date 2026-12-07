import { useEffect, useRef, useState } from 'react';
import { useToast } from '../components/ui/toast';
import { fehlerText } from '../lib/apiFehler';

interface Stand<T> {
    fuer: string | null;
    ergebnis: T | null;
    fehler: string | null;
}

/**
 * Eine Anfrage je Schlüssel, z. B. „KI liest diese PDF“: Ein neuer Schlüssel oder das Schließen bricht
 * die laufende Anfrage ab, späte Antworten werden verworfen. `onErgebnis` läuft einmal je Antwort.
 * Fehler gehen als Toast hinaus und stehen in `fehler`. `schluessel = null` fragt nichts.
 */
export function useAbbrechbareAnfrage<T>(
    schluessel: string | null,
    lade: (signal: AbortSignal) => Promise<T>,
    onErgebnis: (ergebnis: T) => void,
    ersatzFehler: string,
) {
    const zeigeFehler = useToast().error;
    const [stand, setStand] = useState<Stand<T>>({ fuer: null, ergebnis: null, fehler: null });
    const aktuell = useRef({ lade, onErgebnis, zeigeFehler, ersatzFehler });
    useEffect(() => { aktuell.current = { lade, onErgebnis, zeigeFehler, ersatzFehler }; });

    useEffect(() => {
        if (!schluessel) return;
        const abbruch = new AbortController();
        aktuell.current.lade(abbruch.signal)
            .then(ergebnis => {
                if (abbruch.signal.aborted) return;
                setStand({ fuer: schluessel, ergebnis, fehler: null });
                aktuell.current.onErgebnis(ergebnis);
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                const text = fehlerText(err, aktuell.current.ersatzFehler);
                setStand({ fuer: schluessel, ergebnis: null, fehler: text });
                aktuell.current.zeigeFehler(text);
            });
        return () => abbruch.abort();
    }, [schluessel]);

    const passt = schluessel !== null && stand.fuer === schluessel;
    return {
        laedt: schluessel !== null && !passt,
        ergebnis: passt ? stand.ergebnis : null,
        fehler: passt ? stand.fehler : null,
    };
}
