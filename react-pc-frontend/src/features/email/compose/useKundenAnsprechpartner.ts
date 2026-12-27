import { useEffect, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import type { Ansprechpartner } from '../../ansprechpartner/ansprechpartnerEntwurf';
import { ANSPRECHPARTNER_LADEFEHLER, ladeKundenAnsprechpartner } from '../../ansprechpartner/kundenAnsprechpartner';

/**
 * Ansprechpartner des Kunden, an den die Mail geht. `liste` ist `undefined`, solange kein
 * Kunde feststeht oder noch geladen wird (`laedt`); nach einem Fehler (Toast) bleibt es dabei
 * und die Mail lässt sich ohne Auswahl schreiben.
 */
export function useKundenAnsprechpartner(kundeId: number | undefined): { liste: Ansprechpartner[] | undefined; laedt: boolean } {
    const toast = useToast();
    const [geladen, setGeladen] = useState<{ kundeId: number; liste: Ansprechpartner[] | undefined } | null>(null);

    useEffect(() => {
        if (!kundeId) return;
        const abbruch = new AbortController();
        ladeKundenAnsprechpartner(kundeId, abbruch.signal)
            .then(liste => { if (!abbruch.signal.aborted) setGeladen({ kundeId, liste }); })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                setGeladen({ kundeId, liste: undefined });
                toast.error(fehlerText(err, ANSPRECHPARTNER_LADEFEHLER));
            });
        return () => abbruch.abort();
    }, [kundeId, toast]);

    const passend = kundeId !== undefined && geladen?.kundeId === kundeId ? geladen : null;
    return { liste: passend?.liste, laedt: !!kundeId && !passend };
}
