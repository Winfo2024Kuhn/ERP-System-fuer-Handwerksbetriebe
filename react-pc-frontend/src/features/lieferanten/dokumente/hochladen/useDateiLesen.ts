import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { LESE_GRENZE_MS } from '../../../../components/dokumentPruefen/lesen';
import { fehlerText } from '../../../../lib/apiFehler';
import type { GelesenerEintrag } from './dokumentFormular';
import { liesDatei } from './hochladenApi';
import type { LeseAusgang } from './leseHinweis';

export interface LeseErgebnis {
    ausgang: LeseAusgang;
    eintraege: GelesenerEintrag[];
    /** Meldung des Servers bei einem Fehler. */
    meldung: string | null;
}

/**
 * Liest eine gewählte Datei aus. Jeder Lauf endet genau einmal: gelesen, Fehler, nach 90 Sekunden oder
 * weil der Nutzer selbst einträgt. Was danach noch kommt, wird verworfen.
 */
export function useDateiLesen(onFertig: (ergebnis: LeseErgebnis) => void) {
    const [datei, setDatei] = useState<File | null>(null);
    const [liest, setLiest] = useState(false);
    const lauf = useRef<{ abbruch: AbortController; beende: (ergebnis: LeseErgebnis) => void } | null>(null);
    const fertigRef = useRef(onFertig);
    useLayoutEffect(() => { fertigRef.current = onFertig; });
    useEffect(() => () => lauf.current?.abbruch.abort(), []);

    const lies = useCallback((lieferantId: number | string, neu: File) => {
        lauf.current?.abbruch.abort();
        const abbruch = new AbortController();
        const beende = (ergebnis: LeseErgebnis) => {
            if (abbruch.signal.aborted) return;
            abbruch.abort();
            setLiest(false);
            fertigRef.current(ergebnis);
        };
        const grenze = setTimeout(() => beende({ ausgang: 'ZEIT', eintraege: [], meldung: null }), LESE_GRENZE_MS);
        abbruch.signal.addEventListener('abort', () => clearTimeout(grenze));
        lauf.current = { abbruch, beende };
        setDatei(neu);
        setLiest(true);
        liesDatei(lieferantId, neu, abbruch.signal)
            .then((eintraege) => beende({ ausgang: 'GELESEN', eintraege, meldung: null }))
            .catch((err: unknown) => beende({ ausgang: 'FEHLER', eintraege: [], meldung: fehlerText(err, 'Die Datei konnte nicht gelesen werden.') }));
    }, []);

    /** Nicht länger warten: leere Felder zeigen. */
    const selbstEintragen = useCallback(() => lauf.current?.beende({ ausgang: 'SELBST', eintraege: [], meldung: null }), []);

    /** Zurück zur Dateiauswahl. */
    const verwirf = useCallback(() => {
        lauf.current?.abbruch.abort();
        setDatei(null);
        setLiest(false);
    }, []);

    return { datei, liest, lies, selbstEintragen, verwirf };
}
