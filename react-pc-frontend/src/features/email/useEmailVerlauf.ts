import { useCallback, useEffect, useState } from 'react';
import type { EmailThread } from './thread/threadTypes';

interface Geladen { fuer: number; verlauf: EmailThread | null }

const holeVerlauf = (id: number): Promise<EmailThread | null> => fetch(`/api/emails/${id}/thread`)
    .then(res => (res.ok ? res.json() as Promise<EmailThread> : null))
    .catch(() => null);

/**
 * Verlauf der gewählten Mail (`GET /api/emails/{id}/thread`). Gilt nur, solange er zur gewählten Mail gehört:
 * Späte Antworten einer vorher gewählten Mail zählen nicht, bis dahin ist `laedt` an. Scheitert das Laden, ist
 * `verlauf` leer und die Spalte zeigt den Hinweis.
 */
export function useEmailVerlauf(emailId: number | undefined) {
    const [geladen, setGeladen] = useState<Geladen | null>(null);

    useEffect(() => {
        if (!emailId) return;
        let aktiv = true;
        void holeVerlauf(emailId).then(verlauf => { if (aktiv) setGeladen({ fuer: emailId, verlauf }); });
        return () => { aktiv = false; };
    }, [emailId]);

    /** Nach dem Löschen eines Entwurfs; scheitert es, bleibt der bisherige Verlauf stehen. */
    const neuLaden = useCallback(async () => {
        if (!emailId) return;
        const verlauf = await holeVerlauf(emailId);
        if (verlauf) setGeladen(vorher => (vorher && vorher.fuer !== emailId ? vorher : { fuer: emailId, verlauf }));
    }, [emailId]);

    const aktuell = emailId && geladen?.fuer === emailId ? geladen : null;
    return { verlauf: aktuell?.verlauf ?? null, laedt: !!emailId && !aktuell, neuLaden };
}
