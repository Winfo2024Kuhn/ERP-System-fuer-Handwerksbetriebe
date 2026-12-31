import { useCallback, useEffect, useState } from 'react';
import { KEIN_EINGANG, ladeEingangAnzahl, type EingangAnzahl } from './belegeApi';

/** Zahlen an den Stapeln „Noch zu prüfen“. `null`, solange noch keine Antwort da war. */
export function useEingangAnzahl() {
    const [anzahl, setAnzahl] = useState<EingangAnzahl | null>(null);
    const [version, setVersion] = useState(0);
    useEffect(() => {
        const abbruch = new AbortController();
        ladeEingangAnzahl(abbruch.signal)
            .then((neu) => { if (!abbruch.signal.aborted) setAnzahl(neu); })
            // Nur die Zahlen: Sie bleiben beim letzten Stand, Fehler meldet die Liste selbst.
            .catch(() => { if (!abbruch.signal.aborted) setAnzahl((alt) => alt ?? KEIN_EINGANG); });
        return () => abbruch.abort();
    }, [version]);
    const neuLaden = useCallback(() => setVersion((v) => v + 1), []);
    return { anzahl, neuLaden };
}
