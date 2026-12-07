import { useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';
import type { Abteilung } from './mitarbeiterTypen';

const FEHLER = 'Abteilungen konnten nicht geladen werden.';

/** Abteilungen für den Bearbeiten-Dialog der Seite „Mitarbeiter“; lädt einmal beim Öffnen der Seite. */
export function useAbteilungen(): Abteilung[] {
    const zeigeFehler = useToast().error;
    const [abteilungen, setAbteilungen] = useState<Abteilung[]>([]);
    useEffect(() => {
        const abbruch = new AbortController();
        apiJson<Abteilung[]>('/api/abteilungen', { signal: abbruch.signal }, FEHLER)
            .then(liste => { if (!abbruch.signal.aborted) setAbteilungen(liste); })
            .catch((err: unknown) => { if (!abbruch.signal.aborted) zeigeFehler(fehlerText(err, FEHLER)); });
        return () => abbruch.abort();
    }, [zeigeFehler]);
    return abteilungen;
}
