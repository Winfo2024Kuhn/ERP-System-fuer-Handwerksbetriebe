import { useEffect, useState } from 'react';
import { toSafeResourceUrl } from '../lib/htmlSanitizer';

const LADEFEHLER = 'Die PDF konnte nicht geladen werden.';

interface Stand {
    quelle: File | string | null;
    url: string | null;
    fehler: string | null;
}

/** Nur Pfade der eigenen Seite („/api/…“) werden geladen, nie fremde Adressen. */
const eigenerPfad = (quelle: string) => toSafeResourceUrl(quelle, []).startsWith('/');

/**
 * Blob-Adresse für eine PDF-Vorschau: aus einer gewählten Datei oder einer Adresse des eigenen Servers
 * (geladen als Blob, damit der Browser sie einbettet statt herunterlädt). Die Adresse wird beim Wechsel
 * und beim Schließen freigegeben, späte Antworten werden verworfen.
 */
export function usePdfAdresse(quelle: File | string | null) {
    const [stand, setStand] = useState<Stand>({ quelle: null, url: null, fehler: null });
    const unzulaessig = typeof quelle === 'string' && !eigenerPfad(quelle);

    useEffect(() => {
        if (!quelle || unzulaessig) return;
        const abbruch = new AbortController();
        let url: string | null = null;
        const blob: Promise<Blob> = typeof quelle === 'string'
            ? fetch(quelle, { signal: abbruch.signal }).then(res => {
                if (!res.ok) throw new Error(LADEFEHLER);
                return res.blob();
            })
            : Promise.resolve(quelle);
        blob
            .then(inhalt => {
                if (abbruch.signal.aborted) return;
                // Typ immer setzen: Ohne „application/pdf“ zeigt der Browser keine Vorschau.
                url = URL.createObjectURL(new Blob([inhalt], { type: 'application/pdf' }));
                setStand({ quelle, url, fehler: null });
            })
            .catch(() => {
                if (!abbruch.signal.aborted) setStand({ quelle, url: null, fehler: LADEFEHLER });
            });
        return () => {
            abbruch.abort();
            if (url) URL.revokeObjectURL(url);
        };
    }, [quelle, unzulaessig]);

    const aktuell = stand.quelle === quelle && !!quelle;
    return {
        url: aktuell ? stand.url : null,
        fehler: unzulaessig ? LADEFEHLER : aktuell ? stand.fehler : null,
        laedt: !!quelle && !unzulaessig && !aktuell,
    };
}
