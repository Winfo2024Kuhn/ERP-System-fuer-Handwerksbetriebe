import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';

interface Optionen {
    /** Endpunkt ohne Parameter, z. B. `/api/buchhaltung/kassenbuch`. */
    pfad: string;
    /** Nur der sichtbare Reiter lädt. */
    aktiv: boolean;
    vonStart: string;
    bisStart: string;
    fehlertext: string;
}

/**
 * Daten für einen Zeitraum (`?von=…&bis=…`), z. B. Kassenbuch oder Auswertung. Lädt, sobald
 * der Reiter sichtbar ist und bei jeder Änderung von „von“/„bis“; der Ladehinweis steht sofort.
 * Späte Antworten eines alten Zeitraums verfallen, Fehler erscheinen als Toast.
 */
export function useZeitraumDaten<T>({ pfad, aktiv, vonStart, bisStart, fehlertext }: Optionen) {
    const toast = useToast();
    const [von, setVon] = useState(vonStart);
    const [bis, setBis] = useState(bisStart);
    const [daten, setDaten] = useState<T | null>(null);
    const [laedt, setLaedt] = useState(false);
    const [version, setVersion] = useState(0);

    // Reiter, Zeitraum oder „Aktualisieren“: Ladehinweis sofort, bevor der Effekt lädt.
    const anlass = aktiv ? JSON.stringify([von, bis, version]) : null;
    const [letzterAnlass, setLetzterAnlass] = useState<string | null>(null);
    if (anlass !== letzterAnlass) {
        setLetzterAnlass(anlass);
        if (anlass !== null) setLaedt(true);
    }

    useEffect(() => {
        if (!aktiv) return;
        const abbruch = new AbortController();
        const params = new URLSearchParams();
        if (von) params.set('von', von);
        if (bis) params.set('bis', bis);
        apiJson<T>(`${pfad}?${params}`, { signal: abbruch.signal }, fehlertext)
            .then((neu) => { if (!abbruch.signal.aborted) setDaten(neu); })
            .catch((err: unknown) => { if (!abbruch.signal.aborted) toast.error(fehlerText(err, fehlertext)); })
            .finally(() => { if (!abbruch.signal.aborted) setLaedt(false); });
        return () => abbruch.abort();
    }, [aktiv, pfad, von, bis, version, fehlertext, toast]);

    const neuLaden = useCallback(() => setVersion((v) => v + 1), []);
    return { daten, laedt, von, bis, setVon, setBis, neuLaden };
}
