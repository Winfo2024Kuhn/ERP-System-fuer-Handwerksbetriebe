import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { fehlerText } from '../lib/apiFehler';

/** Eine Seite einer Liste vom Server. */
export interface ListenSeite<T> {
    eintraege: T[];
    gesamt: number;
}

/** Lädt Seite `seite` (ab 0). `signal` bricht veraltete Abfragen ab. */
export type SeitenLader<T> = (seite: number, signal: AbortSignal) => Promise<ListenSeite<T>>;

interface Stand<T> {
    schluessel: string | null;
    eintraege: T[];
    gesamt: number;
    seite: number;
    laedt: boolean;
    laedtMehr: boolean;
    fehler: string | null;
}

/** Was {@link useNachladeListe} zurückgibt. */
export interface NachladeListe<T> {
    eintraege: T[];
    gesamt: number;
    laedt: boolean;
    laedtMehr: boolean;
    fehler: string | null;
    mehrLaden: () => void;
    neuLaden: () => void;
    /** Alle bisher geladenen Seiten frisch holen, z. B. nach einer Änderung an einem Eintrag. Die Liste bleibt so lang, wie sie war; „Mehr laden“ ist so lange gesperrt. */
    aktualisiere: () => void;
    /** Einen geänderten Eintrag an seiner Stelle austauschen (z. B. nach Zuordnen), ohne neu zu laden. */
    ersetze: (eintrag: T) => void;
}

const leer = <T,>(schluessel: string | null): Stand<T> => ({
    schluessel, eintraege: [], gesamt: 0, seite: 0, laedt: schluessel !== null, laedtMehr: false, fehler: null,
});

/** Holt die Seiten 0 bis `letzte` nacheinander, damit eine lange Liste den Server nicht mit Anfragen überhäuft. */
async function ladeSeiten<T>(lader: SeitenLader<T>, letzte: number, signal: AbortSignal, schluesselVon: (eintrag: T) => string | number) {
    const erste = await lader(0, signal);
    let { eintraege, gesamt } = erste;
    let seite = 0;
    while (seite < letzte && eintraege.length < gesamt && !signal.aborted) {
        const weitere = await lader(++seite, signal);
        eintraege = [...new Map([...eintraege, ...weitere.eintraege].map((e) => [schluesselVon(e), e])).values()];
        gesamt = weitere.gesamt;
    }
    return { eintraege, gesamt, seite };
}

/**
 * Liste, die seitenweise vom Server kommt („Mehr laden“). Wechselt `schluessel`
 * (z. B. anderer Ordner, andere Suche), beginnt sie leer bei Seite 1; späte
 * Antworten alter Abfragen werden verworfen. `schluessel = null` lädt nichts.
 *
 * Fehler gehen an `meldeFehler` (Toast); beim ersten Laden steht der Text
 * zusätzlich in `fehler`, damit die Liste einen Fehler-Zustand zeigen kann.
 */
export function useNachladeListe<T extends { id: number }>(schluessel: string | null, lader: SeitenLader<T>, meldeFehler: (text: string) => void): NachladeListe<T>;
/** Für Einträge ohne `id`: `eintragSchluessel` sagt, woran ein Eintrag wiederzuerkennen ist (Doppelte beim Nachladen). */
export function useNachladeListe<T>(schluessel: string | null, lader: SeitenLader<T>, meldeFehler: (text: string) => void, eintragSchluessel: (eintrag: T) => string | number): NachladeListe<T>;
export function useNachladeListe<T>(
    schluessel: string | null, lader: SeitenLader<T>, meldeFehler: (text: string) => void,
    eintragSchluessel: (eintrag: T) => string | number = (eintrag) => (eintrag as { id: number }).id,
): NachladeListe<T> {
    const [stand, setStand] = useState<Stand<T>>(() => leer(schluessel));
    /** Jedes neue Objekt löst ein Laden aus; `alles` holt so viele Seiten, wie gerade da sind. */
    const [auftrag, setAuftrag] = useState({ alles: false });
    const seiteRef = useRef(0);
    const laderRef = useRef(lader);
    const meldeRef = useRef(meldeFehler);
    const schluesselRef = useRef(eintragSchluessel);
    const mehrAbbruchRef = useRef<AbortController | null>(null);
    useLayoutEffect(() => {
        laderRef.current = lader;
        meldeRef.current = meldeFehler;
        schluesselRef.current = eintragSchluessel;
        seiteRef.current = stand.seite;
    });

    if (stand.schluessel !== schluessel) setStand(leer(schluessel));

    useEffect(() => {
        if (schluessel === null) return;
        const abbruch = new AbortController();
        mehrAbbruchRef.current?.abort();
        // Nach einem Schlüsselwechsel steht `seiteRef` wieder auf 0
        const letzte = auftrag.alles ? seiteRef.current : 0;
        ladeSeiten(laderRef.current, letzte, abbruch.signal, schluesselRef.current)
            .then((geladen) => {
                if (abbruch.signal.aborted) return;
                setStand({ schluessel, ...geladen, laedt: false, laedtMehr: false, fehler: null });
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                const text = fehlerText(err, 'Die Liste konnte nicht geladen werden.');
                setStand((s) => ({ ...s, laedt: false, laedtMehr: false, fehler: text }));
                meldeRef.current(text);
            });
        return () => abbruch.abort();
    }, [schluessel, auftrag]);

    /** `aktualisiere` läuft: Eine jetzt nachgeladene Seite würde seine Antwort wieder überschreiben. */
    const frischtAuf = auftrag.alles && stand.laedt && stand.eintraege.length > 0;

    const mehrLaden = useCallback(() => {
        if (frischtAuf || stand.laedtMehr || stand.eintraege.length >= stand.gesamt) return;
        const abbruch = new AbortController();
        mehrAbbruchRef.current = abbruch;
        const naechste = stand.seite + 1;
        setStand((s) => ({ ...s, laedtMehr: true }));
        laderRef.current(naechste, abbruch.signal)
            .then((seite) => {
                if (abbruch.signal.aborted) return;
                setStand((s) => {
                    const bekannt = new Set(s.eintraege.map(schluesselRef.current));
                    const neu = seite.eintraege.filter((e) => !bekannt.has(schluesselRef.current(e)));
                    return { ...s, eintraege: [...s.eintraege, ...neu], gesamt: seite.gesamt, seite: naechste, laedtMehr: false };
                });
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                setStand((s) => ({ ...s, laedtMehr: false }));
                meldeRef.current(fehlerText(err, 'Weitere Einträge konnten nicht geladen werden.'));
            });
    }, [frischtAuf, stand.laedtMehr, stand.eintraege.length, stand.gesamt, stand.seite]);

    /** Erste Seite neu laden; die bisherige Liste bleibt bis zur Antwort stehen. */
    const neuLaden = useCallback(() => {
        setStand((s) => ({ ...s, laedt: true, fehler: null }));
        setAuftrag({ alles: false });
    }, []);

    const aktualisiere = useCallback(() => {
        setStand((s) => ({ ...s, laedt: true, fehler: null }));
        setAuftrag({ alles: true });
    }, []);

    const ersetze = useCallback((eintrag: T) => {
        const gesucht = schluesselRef.current(eintrag);
        setStand((s) => (s.eintraege.some((e) => schluesselRef.current(e) === gesucht)
            ? { ...s, eintraege: s.eintraege.map((e) => (schluesselRef.current(e) === gesucht ? eintrag : e)) }
            : s));
    }, []);

    return {
        eintraege: stand.eintraege,
        gesamt: stand.gesamt,
        laedt: stand.laedt,
        laedtMehr: stand.laedtMehr || frischtAuf,
        fehler: stand.fehler,
        mehrLaden,
        neuLaden,
        aktualisiere,
        ersetze,
    };
}
