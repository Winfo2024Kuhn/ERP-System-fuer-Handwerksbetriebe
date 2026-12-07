import { useCallback, useRef, useState, type ChangeEvent } from 'react';
import { useToast } from '../../components/ui/toast';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import type { Beleg } from '../../types';

const FEHLER = 'Der Beleg konnte nicht hochgeladen werden.';

/**
 * Beleg aus einer Datei hochladen (Bild oder PDF). `dateiFeld` gehört an ein verstecktes
 * `<input type="file">`, `waehleDatei` öffnet die Auswahl. Der Erfolgs-Toast sagt nur dann,
 * dass die KI liest, wenn der Server den Beleg wirklich zum Auslesen eingereiht hat. Danach
 * ruft der Hook `nachErfolg` (Liste und Eingang-Zahl neu laden); Fehler erscheinen als Toast.
 */
export function useBelegHochladen(nachErfolg: () => void) {
    const toast = useToast();
    const dateiFeld = useRef<HTMLInputElement>(null);
    const [laedtHoch, setLaedtHoch] = useState(false);

    const waehleDatei = useCallback(() => dateiFeld.current?.click(), []);

    const beiDatei = useCallback(async (e: ChangeEvent<HTMLInputElement>) => {
        const datei = e.target.files?.[0];
        if (!datei) return;
        setLaedtHoch(true);
        try {
            const daten = new FormData();
            daten.append('datei', datei);
            let res: Response;
            try {
                res = await fetch('/api/buchhaltung/belege', { method: 'POST', body: daten });
            } catch {
                toast.error(KEINE_VERBINDUNG);
                return;
            }
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, FEHLER));
                return;
            }
            const beleg = await res.json().catch(() => null) as Pick<Beleg, 'kiAnalyseStatus'> | null;
            const kiLiest = beleg?.kiAnalyseStatus === 'PENDING' || beleg?.kiAnalyseStatus === 'LAEUFT';
            toast.success(kiLiest ? 'Beleg hochgeladen. Die KI liest ihn gerade.' : 'Beleg hochgeladen.');
            nachErfolg();
        } finally {
            setLaedtHoch(false);
            if (dateiFeld.current) dateiFeld.current.value = '';
        }
    }, [nachErfolg, toast]);

    return { dateiFeld, laedtHoch, waehleDatei, beiDatei };
}
