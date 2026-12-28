import { useEffect, useLayoutEffect, useRef } from 'react';

/** Der Server verschickt wartende Mails alle 30 Sekunden; eine Minute Luft reicht dafür. */
const LUFT_MS = 60_000;
const MINDESTENS_MS = 30_000;
const HOECHSTENS_NACHFRAGEN = 3;

/**
 * Sieht nach, sobald eine wartende Mail raus sein müsste: kurz nach `geplantUm`, höchstens dreimal je Zeitpunkt.
 * Ein neuer Zeitpunkt (der Server hat verschoben) beginnt von vorn, `null` oder das Verlassen der Seite beendet es.
 */
export function useNachMailSehen(geplantUm: string | null, nachsehen: () => Promise<void>): void {
    const nachsehenRef = useRef(nachsehen);
    useLayoutEffect(() => { nachsehenRef.current = nachsehen; });

    useEffect(() => {
        const zeitpunkt = Date.parse(geplantUm ?? '');
        if (Number.isNaN(zeitpunkt)) return;
        let beendet = false;
        let nachfragen = 0;
        let timer: ReturnType<typeof setTimeout>;
        const plane = (ms: number) => {
            timer = setTimeout(() => {
                nachfragen += 1;
                void nachsehenRef.current().then(() => {
                    if (!beendet && nachfragen < HOECHSTENS_NACHFRAGEN) plane(LUFT_MS);
                });
            }, ms);
        };
        plane(Math.max(zeitpunkt + LUFT_MS - Date.now(), MINDESTENS_MS));
        return () => {
            beendet = true;
            clearTimeout(timer);
        };
    }, [geplantUm]);
}
