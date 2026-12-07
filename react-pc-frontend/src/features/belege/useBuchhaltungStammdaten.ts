import { useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';
import type { Sachkonto, Zahlungsart } from '../../types';

/**
 * Aktive Sachkonten und Zahlungsarten für Belegprüfung und Kassenbuch. Einmal beim Öffnen
 * der Seite geladen; ein Fehler erscheint als Toast (vorher nur in der Konsole), die Liste
 * bleibt dann leer.
 */
export function useBuchhaltungStammdaten() {
    const toast = useToast();
    const [sachkonten, setSachkonten] = useState<Sachkonto[]>([]);
    const [zahlungsarten, setZahlungsarten] = useState<Zahlungsart[]>([]);

    useEffect(() => {
        const abbruch = new AbortController();
        const melde = (ersatz: string) => (err: unknown) => {
            if (!abbruch.signal.aborted) toast.error(fehlerText(err, ersatz));
        };
        apiJson<Sachkonto[]>('/api/buchhaltung/sachkonten?nurAktive=true', { signal: abbruch.signal }, 'Die Sachkonten konnten nicht geladen werden.')
            .then((liste) => { if (!abbruch.signal.aborted) setSachkonten(liste); })
            .catch(melde('Die Sachkonten konnten nicht geladen werden.'));
        apiJson<Zahlungsart[]>('/api/buchhaltung/zahlungsarten?nurAktive=true', { signal: abbruch.signal }, 'Die Zahlungsarten konnten nicht geladen werden.')
            .then((liste) => { if (!abbruch.signal.aborted) setZahlungsarten(liste); })
            .catch(melde('Die Zahlungsarten konnten nicht geladen werden.'));
        return () => abbruch.abort();
    }, [toast]);

    return { sachkonten, zahlungsarten };
}
