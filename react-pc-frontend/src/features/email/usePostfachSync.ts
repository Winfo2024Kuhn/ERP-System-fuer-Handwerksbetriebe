import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiAnfrage, fehlerText } from '../../lib/apiFehler';

export const SYNC_FEHLER = 'Die Synchronisierung hat nicht geklappt. Bitte versuch es gleich noch einmal.';

/** Antwort von `POST /api/emails/abrufen`; `meldung` ist ein fertiger Satz für die Oberfläche. */
interface SyncAntwort {
    status: 'FERTIG' | 'LAEUFT' | 'FEHLER' | 'KEIN_POSTFACH' | 'AUS';
    meldung: string;
}

async function synchronisierePostfaecher(): Promise<SyncAntwort> {
    const res = await apiAnfrage('/api/emails/abrufen', { method: 'POST' }, SYNC_FEHLER);
    const daten = await res.json().catch(() => null) as Partial<SyncAntwort> | null;
    if (!daten?.status || !daten.meldung) throw new Error(SYNC_FEHLER);
    return { status: daten.status, meldung: daten.meldung };
}

/**
 * Fragt die Mail-Server auf Knopfdruck ab (bis etwa 25 s). Danach läuft `onSynchronisiert` in der Fassung des
 * letzten Renderns: Hat der Nutzer inzwischen den Ordner gewechselt, lädt die Seite den neuen Ordner nach.
 * `ansage` ist der Text für Screenreader, solange es läuft.
 */
export function usePostfachSync(onSynchronisiert: () => void) {
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);
    const [ansage, setAnsage] = useState('');
    // Sperrt den zweiten Klick eines Doppelklicks, bevor `disabled` gerendert ist.
    const laeuftRef = useRef(false);
    const offenRef = useRef(true);
    const rueckrufRef = useRef(onSynchronisiert);
    useLayoutEffect(() => { rueckrufRef.current = onSynchronisiert; }, [onSynchronisiert]);
    useEffect(() => {
        offenRef.current = true;
        return () => { offenRef.current = false; };
    }, []);

    const synchronisieren = useCallback(async () => {
        if (laeuftRef.current) return;
        laeuftRef.current = true;
        setLaeuft(true);
        setAnsage('E-Mails werden synchronisiert …');
        try {
            const { status, meldung } = await synchronisierePostfaecher();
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
            toast.error(fehlerText(fehler, SYNC_FEHLER));
        } finally {
            laeuftRef.current = false;
            setLaeuft(false);
        }
    }, [toast]);

    return { laeuft, ansage, synchronisieren };
}
