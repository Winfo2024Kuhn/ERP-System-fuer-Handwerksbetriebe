import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { KeinZugriffFehler, ladeMinijobGrenzen, type MinijobGrenze } from './minijobGrenzen';

export type GrenzenZustand =
    | { art: 'laedt' }
    | { art: 'fehler'; meldung: string }
    /** Keine Berechtigung für die Lohn-Stammdaten: still, ohne Fehlermeldung. */
    | { art: 'keinZugriff' }
    | { art: 'fertig'; grenzen: MinijobGrenze[] };

/**
 * Lädt die Minijob-Grenzen (wenige Zeilen, eine pro Jahr) und lädt auf Wunsch neu.
 * Späte Antworten eines überholten Abrufs verwirft der `AbortController`.
 */
export function useMinijobGrenzen(aktiv = true) {
    const [zustand, setZustand] = useState<GrenzenZustand>({ art: 'laedt' });
    const [runde, setRunde] = useState(0);
    const { error: zeigeFehler } = useToast();

    useEffect(() => {
        if (!aktiv) return;
        const abbruch = new AbortController();
        ladeMinijobGrenzen(abbruch.signal)
            .then(grenzen => setZustand({ art: 'fertig', grenzen }))
            .catch(err => {
                if (abbruch.signal.aborted) return;
                if (err instanceof KeinZugriffFehler) {
                    setZustand({ art: 'keinZugriff' });
                    return;
                }
                const meldung = fehlerText(err, 'Die Minijob-Grenzen konnten nicht geladen werden.');
                setZustand({ art: 'fehler', meldung });
                zeigeFehler(meldung);
            });
        return () => abbruch.abort();
    }, [aktiv, runde, zeigeFehler]);

    const neuLaden = useCallback(() => setRunde(r => r + 1), []);
    return { zustand, neuLaden };
}
