import { useCallback, useLayoutEffect, useRef } from 'react';

/** Führt eine Aufgabe aus, während nichts gespeichert wird. */
export type OhneSpeichern = <A>(aufgabe: () => Promise<A>) => Promise<A>;

/**
 * Speichern und Umstellen der Umsatzsteuer schreiben dasselbe Dokument. Liefe beides
 * gleichzeitig, meldete der Server einen Versionskonflikt oder eine alte Antwort
 * überschriebe die neue Umsatzsteuer. Deshalb nacheinander: `speichern` wartet, bis
 * `ohneSpeichern` fertig ist, und umgekehrt.
 */
export function useSpeicherReihenfolge<T>(speichereJetzt: () => Promise<T>) {
    const neuesteFassung = useRef(speichereJetzt);
    useLayoutEffect(() => { neuesteFassung.current = speichereJetzt; });

    const speichertRef = useRef<Promise<unknown> | null>(null);
    const andereAufgabeRef = useRef<Promise<unknown> | null>(null);
    /** Wartet schon ein Speichern, hängen sich weitere Aufrufe daran an. */
    const wartendesSpeichernRef = useRef<Promise<T> | null>(null);

    const speichern = useCallback((): Promise<T> => {
        const starte = () => {
            const lauf = neuesteFassung.current();
            const merker = beendet(lauf).then(() => {
                if (speichertRef.current === merker) speichertRef.current = null;
            });
            speichertRef.current = merker;
            return lauf;
        };
        if (!andereAufgabeRef.current) return starte();
        wartendesSpeichernRef.current ??= (async () => {
            while (andereAufgabeRef.current) await andereAufgabeRef.current;
            wartendesSpeichernRef.current = null;
            return starte();
        })();
        return wartendesSpeichernRef.current;
    }, []);

    const ohneSpeichern: OhneSpeichern = useCallback(async aufgabe => {
        while (speichertRef.current || andereAufgabeRef.current) await (speichertRef.current ?? andereAufgabeRef.current);
        const lauf = aufgabe();
        const merker = beendet(lauf).then(() => { andereAufgabeRef.current = null; });
        andereAufgabeRef.current = merker;
        return lauf;
    }, []);

    /** Für das automatische Speichern: Es lässt die Runde aus, statt zu warten. */
    const speichernWartet = useCallback(() => andereAufgabeRef.current !== null, []);

    return { speichern, ohneSpeichern, speichernWartet };
}

/** Wartet auf das Ende, egal ob es klappt. Den Fehler bekommt, wer den Lauf gestartet hat. */
const beendet = (lauf: Promise<unknown>): Promise<void> => lauf.then(() => { }, () => { });
