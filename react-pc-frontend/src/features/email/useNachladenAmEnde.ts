import { useEffect, useRef } from 'react';

/**
 * Lädt nach, sobald das Listenende (das Element am zurückgegebenen `ref`) in Sicht kommt.
 * `stand` ändert sich mit der Liste: Danach wird neu beobachtet, sonst bliebe ein weiterhin sichtbares Ende stumm.
 */
export function useNachladenAmEnde(nachladen: () => void, automatisch: boolean, stand: string) {
    const ende = useRef<HTMLDivElement | null>(null);
    useEffect(() => {
        const node = ende.current;
        if (!node || !automatisch) return;
        const beobachter = new IntersectionObserver(
            eintraege => { if (eintraege[0]?.isIntersecting) nachladen(); },
            { rootMargin: '200px 0px' }, // Vorlauf, damit am Ende der Liste schon etwas da ist
        );
        beobachter.observe(node);
        return () => beobachter.disconnect();
    }, [nachladen, automatisch, stand]);
    return ende;
}
