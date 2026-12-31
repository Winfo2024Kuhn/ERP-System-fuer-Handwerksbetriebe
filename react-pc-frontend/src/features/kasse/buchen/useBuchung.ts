import { useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { formatEur } from '../../../lib/dezimalZahl';
import type { Beleg } from '../../../types';
import { KasseFehler, type Kassenkonflikt } from '../anfrage';
import { bucheBargeld, ladeKassenstand, type BuchungsAnfrage } from '../kasseApi';

/** Bucht Bargeld, meldet den neuen Bestand und behält bei Fehlern alle Eingaben im Fenster. */
export function useBuchung(onGebucht: (beleg: Beleg) => void) {
    const toast = useToast();
    const [speichert, setSpeichert] = useState(false);
    const [konflikt, setKonflikt] = useState<Kassenkonflikt | null>(null);

    /** `meldung` ist der Satz vor „In der Kasse sind jetzt …“. */
    const buche = (anfrage: BuchungsAnfrage, meldung: string, datei: File | null = null) => {
        setSpeichert(true);
        setKonflikt(null);
        bucheBargeld(anfrage, datei).then(
            (beleg) => ladeKassenstand().then(
                ({ saldo }) => toast.success(`${meldung} In der Kasse sind jetzt ${formatEur(saldo)}.`),
                // Gebucht ist gebucht: Ohne neuen Stand sagt die Meldung nur das.
                () => toast.success(meldung),
            ).then(() => onGebucht(beleg)),
            (err: unknown) => {
                setSpeichert(false);
                if (err instanceof KasseFehler && err.konflikt) setKonflikt(err.konflikt);
                toast.error(fehlerText(err, 'Die Buchung konnte nicht gespeichert werden.'));
            },
        );
    };
    return { speichert, konflikt, vergissKonflikt: () => setKonflikt(null), buche };
}
