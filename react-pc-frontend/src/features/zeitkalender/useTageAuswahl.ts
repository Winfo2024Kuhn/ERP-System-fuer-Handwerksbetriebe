import { useState } from 'react';
import type { MouseEvent } from 'react';
import type { KalenderTag } from './kalenderTypen';
import { arbeitstageImZeitraum, liegtImZeitraum, zeitraumAus } from './tageAuswahl';

/** Mehrere Tage im Monatsraster markieren: mit gedrückter Maustaste ziehen oder Umschalt-Klick. */
export function useTageAuswahl(tage: KalenderTag[]) {
    const [start, setStart] = useState<string | null>(null);
    const [ende, setEnde] = useState<string | null>(null);
    const [zieht, setZieht] = useState(false);
    const zeitraum = zeitraumAus(start, ende);

    const setze = (von: string | null, bis: string | null) => { setStart(von); setEnde(bis); };

    return {
        zeitraum,
        arbeitstage: arbeitstageImZeitraum(tage, zeitraum),
        istMarkiert: (datum: string) => liegtImZeitraum(datum, zeitraum),
        /** Markiert genau diesen einen Tag. */
        nurDiesenTag: (datum: string) => setze(datum, datum),
        aufheben: () => setze(null, null),
        maus: {
            runter: (tag: KalenderTag, e: MouseEvent) => {
                // Umschalt-Klick: Bereich vom letzten Klick bis zu diesem Tag.
                if (e.shiftKey && start) {
                    setEnde(tag.datum);
                    return;
                }
                setZieht(true);
                setze(tag.datum, tag.datum);
            },
            ueber: (tag: KalenderTag) => { if (zieht) setEnde(tag.datum); },
            /** Taste losgelassen oder Raster verlassen; die Markierung bleibt für den Rechtsklick stehen. */
            fertig: () => setZieht(false),
        },
    };
}

export type TageAuswahl = ReturnType<typeof useTageAuswahl>;
