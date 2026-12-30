import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { fehlerText } from '../lib/apiFehler';

interface Stand<T> {
    schluessel: string | null;
    daten: T | null;
    /** Zu welchem Schlüssel `daten` gehört. */
    datenFuer: string | null;
    laedt: boolean;
    fehler: string | null;
}

/**
 * Lädt Daten zu einem Schlüssel (z. B. „Kostenstelle 12, Jahr 2026“) und lädt neu, sobald er wechselt.
 * Späte Antworten alter Abfragen werden verworfen (`AbortController`). `schluessel = null` lädt nichts.
 *
 * Beim Wechsel bleiben die bisherigen Daten stehen und gelten als `veraltet`, bis die neue Antwort da ist:
 * Der Aufrufer entscheidet, ob er sie gedimmt weiterzeigt oder Platzhalter einblendet.
 * Fehler gehen an `meldeFehler` (Toast) und stehen in `fehler` für einen Fehler-Zustand mit „Erneut versuchen“.
 */
export function useGeladeneDaten<T>(
    schluessel: string | null,
    lader: (signal: AbortSignal) => Promise<T>,
    meldeFehler: (text: string) => void,
    ersatzFehler = 'Die Daten konnten nicht geladen werden.',
) {
    const [stand, setStand] = useState<Stand<T>>({ schluessel, daten: null, datenFuer: null, laedt: schluessel !== null, fehler: null });
    const [version, setVersion] = useState(0);
    const laderRef = useRef(lader);
    const meldeRef = useRef(meldeFehler);
    const ersatzRef = useRef(ersatzFehler);
    useLayoutEffect(() => {
        laderRef.current = lader;
        meldeRef.current = meldeFehler;
        ersatzRef.current = ersatzFehler;
    });

    if (stand.schluessel !== schluessel) setStand({ ...stand, schluessel, laedt: schluessel !== null, fehler: null });

    useEffect(() => {
        if (schluessel === null) return;
        const abbruch = new AbortController();
        laderRef.current(abbruch.signal)
            .then((daten) => {
                if (abbruch.signal.aborted) return;
                setStand({ schluessel, daten, datenFuer: schluessel, laedt: false, fehler: null });
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                const text = fehlerText(err, ersatzRef.current);
                setStand((s) => ({ ...s, laedt: false, fehler: text }));
                meldeRef.current(text);
            });
        return () => abbruch.abort();
    }, [schluessel, version]);

    /** Denselben Schlüssel neu laden; die bisherigen Daten bleiben bis zur Antwort stehen. */
    const neuLaden = useCallback(() => {
        setStand((s) => ({ ...s, laedt: true, fehler: null }));
        setVersion((v) => v + 1);
    }, []);

    /** Neuen Stand aus einer Antwort einsetzen (z. B. nach dem Speichern), ohne neu zu laden. */
    const ersetze = useCallback((daten: T) => setStand((s) => ({ ...s, daten, datenFuer: s.schluessel, fehler: null })), []);

    return {
        daten: stand.daten,
        laedt: stand.laedt,
        /** Die Daten gehören noch zum vorherigen Schlüssel. */
        veraltet: stand.daten !== null && stand.datenFuer !== schluessel,
        fehler: stand.fehler,
        neuLaden,
        ersetze,
    };
}
