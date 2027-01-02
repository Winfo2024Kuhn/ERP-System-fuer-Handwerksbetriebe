import { useEffect, useState, type RefObject } from 'react';

/** Liegt das Element im Kopf oder in einem Fenster, das ein Knopf im Kopf geöffnet hat (das (i) hängt am `body`)? */
function gehoertZu(kopf: HTMLElement | null, element: Element | null): boolean {
    if (!kopf || !element) return false;
    if (kopf.contains(element)) return true;
    return Array.from(kopf.querySelectorAll('[aria-controls]'))
        .some(knopf => document.getElementById(knopf.getAttribute('aria-controls') ?? '')?.contains(element));
}

/**
 * Wurde die Suche betreten (Klick ins Feld oder Eingabe), und liegt der Fokus seitdem noch im Kopf?
 * Bloßes Hineintabben zählt nicht, sonst kämen Tastaturnutzer nie an Lesefilter, (i) und „Mehr“ vorbei.
 *
 * Geprüft wird kurz nach jedem Fokuswechsel, wo der Fokus gelandet ist, statt auf `relatedTarget` zu bauen: Das ist in
 * Safari beim Klick auf Knöpfe leer und bei einem Popover außerhalb des Kopfs. Der Klick (`mousedown`) zählt mit, weil
 * kein Fokus-Ereignis kommt, wenn das fokussierte Element verschwindet (Popover schließt sich). Wechselt man nur das
 * Programmfenster, bleibt das Element das aktive und die Ansicht stehen.
 */
export function useFokusImKopf(kopf: RefObject<HTMLElement | null>) {
    const [drin, setDrin] = useState(false);
    useEffect(() => {
        if (!drin) return;
        let timer: ReturnType<typeof setTimeout> | undefined;
        const pruefen = () => {
            clearTimeout(timer);
            timer = setTimeout(() => { if (!gehoertZu(kopf.current, document.activeElement)) setDrin(false); }, 0);
        };
        const ereignisse = ['focusin', 'focusout', 'mousedown'] as const;
        ereignisse.forEach(name => document.addEventListener(name, pruefen, true));
        return () => {
            clearTimeout(timer);
            ereignisse.forEach(name => document.removeEventListener(name, pruefen, true));
        };
    }, [drin, kopf]);
    return { drin, betreten: () => setDrin(true), verlassen: () => setDrin(false) };
}
