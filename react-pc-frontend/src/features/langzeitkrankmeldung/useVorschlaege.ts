import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson, fehlerText } from '../../lib/apiFehler';

/** Seit mindestens vier Wochen am Stück krank, aber noch keine lange Krankheit eingetragen. */
export interface Vorschlag {
    mitarbeiterId: number;
    mitarbeiterName: string;
    beginn: string;
    tage: number;
}

const FEHLER = 'Die Vorschläge für lange Krankheiten konnten nicht geladen werden.';

export function useVorschlaege() {
    const toast = useToast();
    const [vorschlaege, setVorschlaege] = useState<Vorschlag[]>([]);
    const laden = useCallback(() => apiJson<Vorschlag[]>('/api/langzeitkrankmeldungen/vorschlaege', undefined, FEHLER)
        .then((daten) => setVorschlaege(Array.isArray(daten) ? daten : []))
        .catch((err: unknown) => toast.error(fehlerText(err, FEHLER))), [toast]);
    useEffect(() => { void laden(); }, [laden]);
    return { vorschlaege, laden };
}
