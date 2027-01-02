import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiAnfrage, fehlerText } from '../../lib/apiFehler';

export const ABRUF_FEHLER = 'Die E-Mails konnten nicht abgerufen werden. Bitte versuch es gleich noch einmal.';

/** Antwort von `POST /api/emails/abrufen`; `meldung` ist ein fertiger Satz für die Oberfläche. */
interface AbrufAntwort {
    status: 'FERTIG' | 'LAEUFT' | 'FEHLER' | 'KEIN_POSTFACH' | 'AUS';
    meldung: string;
}

async function rufePostfaecherAb(): Promise<AbrufAntwort> {
    const res = await apiAnfrage('/api/emails/abrufen', { method: 'POST' }, ABRUF_FEHLER);
    const daten = await res.json().catch(() => null) as Partial<AbrufAntwort> | null;
    if (!daten?.status || !daten.meldung) throw new Error(ABRUF_FEHLER);
    return { status: daten.status, meldung: daten.meldung };
}

/**
 * Fragt die Mail-Server auf Knopfdruck ab (bis etwa 25 s). Danach läuft `onAbgerufen` in der Fassung des
 * letzten Renderns: Hat der Nutzer inzwischen den Ordner gewechselt, lädt die Seite den neuen Ordner nach.
 * `ansage` ist der Text für Screenreader, solange es läuft.
 */
export function usePostfachAbruf(onAbgerufen: () => void) {
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);
    const [ansage, setAnsage] = useState('');
    // Sperrt den zweiten Klick eines Doppelklicks, bevor `disabled` gerendert ist.
    const laeuftRef = useRef(false);
    const offenRef = useRef(true);
    const rueckrufRef = useRef(onAbgerufen);
    useLayoutEffect(() => { rueckrufRef.current = onAbgerufen; }, [onAbgerufen]);
    useEffect(() => {
        offenRef.current = true;
        return () => { offenRef.current = false; };
    }, []);

    const abrufen = useCallback(async () => {
        if (laeuftRef.current) return;
        laeuftRef.current = true;
        setLaeuft(true);
        setAnsage('E-Mails werden abgerufen …');
        try {
            const { status, meldung } = await rufePostfaecherAb();
            if (!offenRef.current) return;
            // Das Ergebnis liest der Screenreader aus dem Toast vor, nicht zusätzlich aus der Ansage.
            setAnsage('');
            if (status === 'FERTIG') toast.success(meldung);
            else if (status === 'FEHLER') toast.error(meldung);
            else toast.info(meldung);
            rueckrufRef.current();
        } catch (fehler) {
            if (!offenRef.current) return;
            setAnsage('');
            toast.error(fehlerText(fehler, ABRUF_FEHLER));
        } finally {
            laeuftRef.current = false;
            setLaeuft(false);
        }
    }, [toast]);

    return { laeuft, ansage, abrufen };
}
