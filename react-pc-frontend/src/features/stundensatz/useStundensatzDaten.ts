import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { ladeErgebnis } from './stundensatzApi';
import type { StundensatzErgebnis } from './stundensatzTypen';

/** Führt eine Änderung aus und übernimmt das neu gerechnete Ergebnis; `true` bei Erfolg. */
export type Speichere = (anfrage: () => Promise<StundensatzErgebnis>, erfolg?: string) => Promise<boolean>;

interface Stand {
    /** Für welche Abfrage (`jahr#zähler`) dieser Stand gilt. */
    fuer: string;
    ergebnis: StundensatzErgebnis | null;
    fehler: string | null;
}

/**
 * Lädt das Ergebnis eines Jahres und ersetzt es nach jeder Speicheraktion
 * durch die neu gerechnete Antwort des Servers. Ein Jahreswechsel bricht die
 * alte Abfrage ab; späte Antworten (auch von Speicheraktionen) für ein anderes
 * Jahr werden verworfen.
 */
export function useStundensatzDaten(jahr: number) {
    const toast = useToast();
    const zeigeFehler = toast.error;
    const [zaehler, setZaehler] = useState(0);
    const [stand, setStand] = useState<Stand>({ fuer: '', ergebnis: null, fehler: null });
    const [laufend, setLaufend] = useState(0);
    const schluessel = `${jahr}#${zaehler}`;
    const jahrRef = useRef(jahr);
    useEffect(() => { jahrRef.current = jahr; }, [jahr]);

    useEffect(() => {
        const abbruch = new AbortController();
        ladeErgebnis(jahr, abbruch.signal)
            .then(ergebnis => { if (!abbruch.signal.aborted) setStand({ fuer: schluessel, ergebnis, fehler: null }); })
            .catch((e: unknown) => {
                if (abbruch.signal.aborted) return;
                const meldung = fehlerText(e, 'Der Stundensatz konnte nicht berechnet werden.');
                setStand(alt => ({ fuer: schluessel, ergebnis: alt.ergebnis, fehler: meldung }));
                zeigeFehler(meldung);
            });
        return () => abbruch.abort();
    }, [jahr, schluessel, zeigeFehler]);

    const neuLaden = useCallback(() => setZaehler(z => z + 1), []);

    /** Führt eine Änderung aus; `true`, wenn sie geklappt hat. Fehler zeigt ein Toast. */
    const speichere: Speichere = useCallback(async (anfrage, erfolg) => {
        setLaufend(n => n + 1);
        try {
            const neu = await anfrage();
            if (neu.jahr === jahrRef.current) setStand(alt => ({ ...alt, ergebnis: neu, fehler: null }));
            if (erfolg) toast.success(erfolg);
            return true;
        } catch (e) {
            toast.error(fehlerText(e, 'Die Änderung konnte nicht gespeichert werden.'));
            return false;
        } finally {
            setLaufend(n => n - 1);
        }
    }, [toast]);

    const aktuell = stand.ergebnis?.jahr === jahr ? stand.ergebnis : null;
    return {
        /** Ergebnis des gewählten Jahres; `null`, solange es noch nicht da ist. */
        ergebnis: aktuell,
        laedt: stand.fuer !== schluessel,
        fehler: stand.fuer === schluessel ? stand.fehler : null,
        speichert: laufend > 0,
        speichere,
        neuLaden,
    };
}
