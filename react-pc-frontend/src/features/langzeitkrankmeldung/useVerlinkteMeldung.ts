import { useEffect, useState } from 'react';
import { scrolleMittigInDenBlick } from '../../lib/scrollInDenBlick';
import type { Krankmeldung } from './krankmeldung';

/**
 * Die über einen Link geöffnete Krankmeldung. Sie steht auch dann in der Liste, wenn sie im
 * gewählten Filter fehlt (dann ganz oben), und rückt einmal in den Blick, sobald die Liste da ist.
 */
export function useVerlinkteMeldung(meldungen: Krankmeldung[], listeDa: boolean) {
    const [verlinkt, setVerlinkt] = useState<Krankmeldung | null>(null);
    const id = verlinkt?.id;
    useEffect(() => {
        if (id === undefined || !listeDa) return;
        const karte = document.querySelector<HTMLElement>(`[data-meldung-id="${id}"]`);
        // Aufgeklappt ist die Karte höher als ein Handy: „Jetzt dran“ in die Mitte, dann ist auch der Name zu sehen.
        if (karte) scrolleMittigInDenBlick(karte.querySelector('section') ?? karte.querySelector('h3') ?? karte);
    }, [id, listeDa]);

    const sichtbar = !verlinkt ? meldungen
        : meldungen.some((m) => m.id === verlinkt.id) ? meldungen.map((m) => (m.id === verlinkt.id ? verlinkt : m))
            : [verlinkt, ...meldungen];
    return { sichtbar, verlinkt, setVerlinkt };
}
