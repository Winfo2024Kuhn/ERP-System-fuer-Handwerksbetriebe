import { useLayoutEffect, useRef } from 'react';

const KARTEN = '[data-kette-id]';

/** Nächster scrollbarer Vorfahre (im Programm scrollt der Hauptbereich, nicht das Fenster). */
function scrollBereich(element: HTMLElement): HTMLElement | null {
    for (let el = element.parentElement; el; el = el.parentElement) {
        const { overflowY } = window.getComputedStyle(el);
        if ((overflowY === 'auto' || overflowY === 'scroll') && el.scrollHeight > el.clientHeight) return el;
    }
    return (document.scrollingElement as HTMLElement | null) ?? null;
}

/**
 * Hält die letzte sichtbare Karte beim „Mehr laden“ an ihrer Stelle, auch wenn weiter oben
 * Karten dazukommen (z. B. unter „Seit über 2 Monaten keine Rechnung“).
 * `merke` vor dem Nachladen rufen, `listeRef` an den Behälter der Karten hängen.
 */
export function useScrollAnker(laedtMehr: boolean, daten: unknown) {
    const listeRef = useRef<HTMLDivElement>(null);
    const anker = useRef<{ id: string; top: number } | null>(null);

    useLayoutEffect(() => {
        const gemerkt = anker.current;
        if (!gemerkt || laedtMehr) return;
        anker.current = null;
        const karte = Array.from(listeRef.current?.querySelectorAll<HTMLElement>(KARTEN) ?? []).find(el => el.dataset.ketteId === gemerkt.id);
        const verschoben = karte ? karte.getBoundingClientRect().top - gemerkt.top : 0;
        const bereich = karte && verschoben !== 0 ? scrollBereich(karte) : null;
        if (bereich && typeof bereich.scrollBy === 'function') bereich.scrollBy(0, verschoben);
    }, [laedtMehr, daten]);

    const merke = () => {
        const letzte = Array.from(listeRef.current?.querySelectorAll<HTMLElement>(KARTEN) ?? []).at(-1);
        anker.current = letzte?.dataset.ketteId ? { id: letzte.dataset.ketteId, top: letzte.getBoundingClientRect().top } : null;
    };
    return { listeRef, merke };
}
