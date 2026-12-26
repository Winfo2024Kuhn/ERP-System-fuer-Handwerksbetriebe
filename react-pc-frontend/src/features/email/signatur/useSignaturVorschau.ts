import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';

const ENTPRELLT_MS = 300;

export interface VorschauStand {
    /** Zuletzt fertige Vorschau; bleibt stehen, bis die nächste da ist. */
    html: string | null;
    laedt: boolean;
    fehler: boolean;
    erneut: () => void;
}

/**
 * Vorschau vom Server zu den Eingaben in `wert`. Beim Tippen entprellt; eine neue
 * Eingabe bricht die laufende Abfrage ab, späte Antworten überschreiben nichts.
 *
 * `null` heißt: Die Eingaben ergeben gerade nichts Gültiges. Dann wird nichts abgefragt, die alte
 * Vorschau bleibt stehen.
 *
 * `wert` muss gleich bleiben (`useMemo`, Zustand), solange sich nichts ändert.
 */
export function useSignaturVorschau<T extends object>(
    wert: T | null, laden: (wert: T, signal: AbortSignal) => Promise<string>,
): VorschauStand {
    const toast = useToast();
    const [stand, setStand] = useState<{ fuer: T | null; html: string | null; fehler: boolean }>({ fuer: null, html: null, fehler: false });
    const [versuch, setVersuch] = useState(0);
    const fertigFuer = useRef<T | null>(null);
    const sofort = useRef(true);
    const ladenRef = useRef(laden);
    useLayoutEffect(() => { ladenRef.current = laden; });

    useEffect(() => {
        if (wert === null || fertigFuer.current === wert) return;
        const abbruch = new AbortController();
        const uhr = window.setTimeout(() => {
            sofort.current = false;
            ladenRef.current(wert, abbruch.signal)
                .then((html) => {
                    if (abbruch.signal.aborted) return;
                    fertigFuer.current = wert;
                    setStand({ fuer: wert, html, fehler: false });
                })
                .catch((err: unknown) => {
                    if (abbruch.signal.aborted) return;
                    setStand((s) => ({ ...s, fuer: wert, fehler: true }));
                    toast.error(fehlerText(err, 'Vorschau konnte nicht geladen werden.'), { schluessel: 'signatur-vorschau' });
                });
        }, sofort.current ? 0 : ENTPRELLT_MS);
        return () => {
            window.clearTimeout(uhr);
            abbruch.abort();
        };
    }, [wert, versuch, toast]);

    const erneut = useCallback(() => {
        sofort.current = true;
        setStand((s) => ({ ...s, fuer: null, fehler: false }));
        setVersuch((v) => v + 1);
    }, []);

    if (wert === null) return { html: stand.html ?? '', laedt: false, fehler: false, erneut };
    const aktuell = stand.fuer === wert;
    return { html: stand.html, laedt: !aktuell, fehler: aktuell && stand.fehler, erneut };
}
