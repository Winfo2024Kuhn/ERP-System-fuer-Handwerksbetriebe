import { useCallback, useEffect, useState } from 'react';
import { fehlerText } from '../../../lib/apiFehler';
import { pruefeHtml, type GeprueftesHtml } from './signaturApi';

const ENTPRELLT_MS = 600;

interface Stand {
    fuer: string;
    hinweise: string[];
    fehler: string | null;
}

/**
 * Lässt eigenes HTML nach dem Tippen vom Server prüfen und liefert dessen
 * Hinweise. Der Text im Feld bleibt dabei, wie er ist; bereinigt wird er beim
 * Speichern. Bis die neue Antwort da ist, stehen die alten Hinweise weiter da.
 */
export function useHtmlHinweise(html: string) {
    const [stand, setStand] = useState<Stand>({ fuer: '', hinweise: [], fehler: null });
    const leer = !html.trim();
    const geprueft = stand.fuer === html;

    useEffect(() => {
        if (leer || geprueft) return;
        const abbruch = new AbortController();
        const uhr = window.setTimeout(() => {
            pruefeHtml(html, abbruch.signal)
                .then(({ hinweise }) => { if (!abbruch.signal.aborted) setStand({ fuer: html, hinweise, fehler: null }); })
                .catch((err: unknown) => {
                    if (!abbruch.signal.aborted) setStand({ fuer: html, hinweise: [], fehler: fehlerText(err, 'Das HTML konnte nicht geprüft werden.') });
                });
        }, ENTPRELLT_MS);
        return () => {
            window.clearTimeout(uhr);
            abbruch.abort();
        };
    }, [html, leer, geprueft]);

    /** Schon geprüftes HTML (Upload, KI) samt Hinweisen merken, damit es nicht noch einmal geprüft wird. */
    const merke = useCallback((ergebnis: GeprueftesHtml) => setStand({ fuer: ergebnis.html, hinweise: ergebnis.hinweise, fehler: null }), []);

    return { hinweise: leer ? [] : stand.hinweise, fehler: leer ? null : stand.fehler, merke };
}
