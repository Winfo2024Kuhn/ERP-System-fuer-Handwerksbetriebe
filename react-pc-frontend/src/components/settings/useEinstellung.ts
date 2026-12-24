import { useCallback, useLayoutEffect, useRef, useState } from 'react';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';

/** Stand einer Einstellung auf dem Server, wie ihn Verzeichnis und Karte gemeinsam nutzen. */
export interface Einstellung<T> {
    /** `null`, solange nichts geladen ist. */
    wert: T | null;
    laedt: boolean;
    fehler: string | null;
    neuLaden: () => void;
    /**
     * Antwort des Speicherns übernehmen, ohne neu zu laden. Ändert sie nur einen Teil (eine Abteilung,
     * einen Nummernkreis), immer als Funktion: `setWert((bisher) => …)` rechnet vom neuesten Stand aus,
     * eine späte Antwort setzt dann nichts anderes zurück. Ist noch nichts geladen, läuft die Funktion nicht.
     */
    setWert: (neu: T | ((bisher: T) => T)) => void;
}

const keinToast = () => {};

/**
 * Holt eine Einstellung einmal für den ganzen Reiter: Das Themen-Verzeichnis
 * zeigt daraus den Stand, die Karte bearbeitet sie. Ladefehler stehen nur in
 * `fehler`; den Toast zeigt erst die Karte, wenn sie offen ist.
 * `schluessel = null` lädt nichts.
 */
export function useEinstellung<T>(schluessel: string | null, lade: (signal: AbortSignal) => Promise<T>, ersatzFehler: string): Einstellung<T> {
    const geladen = useGeladeneDaten(schluessel, lade, keinToast, ersatzFehler);
    const [gespeichert, setGespeichert] = useState<{ basis: T | null; wert: T } | null>(null);
    const { daten } = geladen;
    const basis = useRef(daten);
    useLayoutEffect(() => { basis.current = daten; }, [daten]);
    const setWert = useCallback((neu: T | ((bisher: T) => T)) => {
        const geladenerStand = basis.current;
        setGespeichert((vorher) => {
            const bisher = vorher && vorher.basis === geladenerStand ? vorher.wert : geladenerStand;
            if (typeof neu !== 'function') return { basis: geladenerStand, wert: neu };
            return bisher === null ? vorher : { basis: geladenerStand, wert: (neu as (bisher: T) => T)(bisher) };
        });
    }, []);
    return {
        // Gespeichertes gilt, bis die Einstellung neu geladen ist.
        wert: gespeichert && gespeichert.basis === daten ? gespeichert.wert : daten,
        laedt: geladen.laedt,
        fehler: geladen.fehler,
        neuLaden: geladen.neuLaden,
        setWert,
    };
}
