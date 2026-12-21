import { useCallback, useLayoutEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type { EditorKontext } from '../../components/dokument/staende/standFormat';
import { KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { oeffneDokumentImEditor } from './dokumentOeffnen';

export const NEU_AUS_STORNO_FEHLER = 'Die neue Rechnung konnte nicht erstellt werden.';

export interface NeueRechnungAusStornoOptionen {
    /** Projekt oder Anfrage, in der die Liste steht; geht mit in die Editor-Adresse. */
    kontext: EditorKontext;
    /** Dokumentliste neu holen (nach Erfolg und bei 409, damit der vorhandene Ersatz erscheint). */
    neuLaden: () => void;
}

/**
 * „Neue Rechnung daraus erstellen“: legt aus einer stornierten Rechnung einen Rechnungsentwurf
 * mit denselben Inhalten an (`POST /api/ausgangs-dokumente/{id}/neu-aus-storno`) und öffnet ihn
 * im Dokumenteditor. Während der Anfrage ist jeder weitere Aufruf gesperrt (Doppelklick).
 */
export function useNeueRechnungAusStorno(optionen: NeueRechnungAusStornoOptionen) {
    const toast = useToast();
    const [laeuftFuer, setLaeuftFuer] = useState<number | null>(null);
    const sperre = useRef(false);
    const optionenRef = useRef(optionen);
    useLayoutEffect(() => { optionenRef.current = optionen; });

    const oeffnen = useCallback((entwurf: Pick<AusgangsGeschaeftsDokument, 'id'>) => {
        const { kontext } = optionenRef.current;
        if (!oeffneDokumentImEditor(entwurf.id, kontext)) {
            toast.info('Der Browser hat den neuen Tab blockiert.', {
                dauerMs: 10000,
                aktion: { label: 'Rechnung öffnen', onClick: () => { oeffneDokumentImEditor(entwurf.id, kontext); } },
            });
        }
    }, [toast]);

    const anlegen = useCallback(async (storniert: Pick<AusgangsGeschaeftsDokument, 'id'>) => {
        if (sperre.current) return;
        sperre.current = true;
        setLaeuftFuer(storniert.id);
        try {
            let res: Response;
            try {
                res = await fetch(`/api/ausgangs-dokumente/${encodeURIComponent(storniert.id)}/neu-aus-storno`, { method: 'POST' });
            } catch {
                toast.error(KEINE_VERBINDUNG);
                return;
            }
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, NEU_AUS_STORNO_FEHLER));
                // 409: Es gibt schon einen Ersatz – die Liste zeigt ihn nach dem Neuladen an.
                if (res.status === 409) optionenRef.current.neuLaden();
                return;
            }
            const entwurf = await res.json() as AusgangsGeschaeftsDokument;
            toast.success(`Neue Rechnung ${entwurf.dokumentNummer} als Entwurf erstellt.`);
            oeffnen(entwurf);
            optionenRef.current.neuLaden();
        } catch {
            // Antwort war kein lesbares Dokument: angelegt ist es vielleicht trotzdem.
            toast.error(NEU_AUS_STORNO_FEHLER);
            optionenRef.current.neuLaden();
        } finally {
            sperre.current = false;
            setLaeuftFuer(null);
        }
    }, [toast, oeffnen]);

    return { anlegen, laeuftFuer };
}
