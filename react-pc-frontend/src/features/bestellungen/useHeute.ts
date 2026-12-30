import { useCallback, useEffect, useState } from 'react';
import { isoDatum } from '../../lib/datum';

/**
 * Der heutige Tag für Termine und Alter. Die Seite bleibt oft über Nacht offen: Er springt weiter,
 * wenn sie wieder sichtbar wird oder den Fokus bekommt, oder mit `erneuere()`. Am selben Tag bleibt der Wert derselbe.
 */
export function useHeute() {
    const [heute, setHeute] = useState(() => new Date());
    const erneuere = useCallback(() => {
        const jetzt = new Date();
        setHeute(bisher => (isoDatum(bisher) === isoDatum(jetzt) ? bisher : jetzt));
    }, []);
    useEffect(() => {
        const pruefe = () => { if (document.visibilityState === 'visible') erneuere(); };
        document.addEventListener('visibilitychange', pruefe);
        window.addEventListener('focus', erneuere);
        return () => {
            document.removeEventListener('visibilitychange', pruefe);
            window.removeEventListener('focus', erneuere);
        };
    }, [erneuere]);
    return { heute, erneuere };
}
