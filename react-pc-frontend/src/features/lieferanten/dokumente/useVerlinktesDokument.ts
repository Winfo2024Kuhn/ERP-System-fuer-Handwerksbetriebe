import { useCallback, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useToast } from '../../../components/ui/toast';
import { idAusAdresse } from '../../../lib/idAusAdresse';
import type { LieferantDokument } from '../../../types';

/**
 * Dokument aus einem Link, z. B. aus der Glocke (`/lieferanten?lieferantId=7&tab=dokumente&dokument=42`).
 * Es ist offen, solange es in der Adresse steht; `schliesse` nimmt es dort heraus.
 */
export function useVerlinktesDokument(lieferantId: number | string, dokumente: LieferantDokument[], geladen: boolean) {
    const toast = useToast();
    const [params, setParams] = useSearchParams();
    // Die Adresse zeigt schon den nächsten Lieferanten, die Seite noch den alten: abwarten.
    const id = params.get('lieferantId') === String(lieferantId) ? idAusAdresse(params, 'dokument') : null;
    const dokument = id !== null && geladen ? dokumente.find(d => d.id === id) ?? null : null;

    const schliesse = useCallback(() => setParams(vorherige => {
        const naechste = new URLSearchParams(vorherige);
        naechste.delete('dokument');
        return naechste;
    }, { replace: true }), [setParams]);

    const fehlt = id !== null && geladen && !dokument;
    useEffect(() => {
        if (!fehlt) return;
        toast.error('Das Dokument ist nicht mehr da. Vielleicht wurde es gelöscht.');
        schliesse();
    }, [fehlt, schliesse, toast]);

    return { dokument, schliesse };
}
