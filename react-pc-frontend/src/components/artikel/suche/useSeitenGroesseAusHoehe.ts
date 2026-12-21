import { useEffect, useRef, useState } from "react";

/**
 * So viele Zeilen werden mindestens geladen, auch wenn rechnerisch weniger
 * hineinpassen. Ein Fenster, das gar keine Treffer mehr zeigt, waere
 * unbrauchbar - dann lieber einmal scrollen.
 */
const MIN_ZEILEN_AUS_HOEHE = 3;

/**
 * Misst, wie viele Zeilen ganz in die Liste passen (`seitenGroesseAusHoehe`).
 *
 * Laeuft nach jedem Laden (`messAnlass`) und bei jeder Groessenaenderung des
 * Rahmens. Der Rahmen nimmt in dieser Betriebsart den ganzen verbleibenden
 * Platz ein (`flex-1`) - seine Hoehe haengt also nicht daran, wie viele Zeilen
 * gerade drinstehen. Ohne das wuerde jede Messung die naechste verkleinern,
 * bis nichts mehr uebrig ist.
 *
 * @returns `rahmen` fuer den Listen-Rahmen und die gemessene Seitengroesse
 *          (`null`, solange noch nicht gemessen wurde oder die Messung aus ist).
 */
export function useSeitenGroesseAusHoehe(aktiv: boolean, messAnlass: unknown) {
    const rahmen = useRef<HTMLDivElement>(null);
    const [seitenGroesse, setSeitenGroesse] = useState<number | null>(null);
    // Die bisher hoechste beobachtete Zeile. Bewusst nur wachsend: Eine Seite
    // ohne zweizeilige Angaben ("+1 weiterer") hat niedrigere Zeilen - wuerde
    // die Rechnung darauf zurueckfallen, passten scheinbar mehr Treffer, die
    // naechste Seite waere wieder zu hoch, und die Liste pendelte endlos
    // zwischen zwei Seitengroessen.
    const groessteZeile = useRef(0);

    useEffect(() => {
        if (!aktiv) return;
        const element = rahmen.current;
        if (!element) return;

        const messen = () => {
            const zeilen = Array.from(element.querySelectorAll("tbody tr"));
            if (zeilen.length === 0) return;
            const hoechste = Math.max(...zeilen.map((z) => z.getBoundingClientRect().height));
            if (hoechste <= 0) return;
            groessteZeile.current = Math.max(groessteZeile.current, hoechste);

            const kopf = element.querySelector("thead")?.getBoundingClientRect().height ?? 0;
            const platz = element.clientHeight - kopf;
            const passend = Math.max(MIN_ZEILEN_AUS_HOEHE, Math.floor(platz / groessteZeile.current));
            setSeitenGroesse((vorher) => (vorher === passend ? vorher : passend));
        };

        messen();
        const beobachter = new ResizeObserver(messen);
        beobachter.observe(element);
        return () => beobachter.disconnect();
    }, [aktiv, messAnlass]);

    return { rahmen, seitenGroesse };
}
