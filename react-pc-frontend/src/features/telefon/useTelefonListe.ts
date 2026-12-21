import { useCallback, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe, type SeitenLader } from '../../hooks/useNachladeListe';

/**
 * Seitenweise Telefon-Liste („Mehr laden“) über den gemeinsamen `useNachladeListe`.
 * Fehler kommen als Toast. Ändert sich `schluessel` (Filter), beginnt die Liste bei Seite 1;
 * zählt `aktualisierung` hoch („Anrufe abrufen“), lädt sie die erste Seite neu und lässt
 * die bisherige Liste bis zur Antwort stehen.
 */
export function useTelefonListe<T extends { id: number }>(schluessel: string, lader: SeitenLader<T>, aktualisierung = 0) {
    const toast = useToast();
    const meldeFehler = useCallback((text: string) => toast.error(text), [toast]);
    const liste = useNachladeListe(schluessel, lader, meldeFehler);

    const [gesehen, setGesehen] = useState(aktualisierung);
    if (gesehen !== aktualisierung) {
        setGesehen(aktualisierung);
        liste.neuLaden();
    }
    return liste;
}
