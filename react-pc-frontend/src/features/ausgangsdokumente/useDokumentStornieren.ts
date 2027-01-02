import { useCallback, useLayoutEffect, useRef } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { zeigeServerHinweis } from '../../lib/serverHinweis';
import { stornoHinweiseAus, zeigeStornoHinweise } from '../../lib/stornoHinweise';
import type { AusgangsGeschaeftsDokument } from '../../types';
import { istRechnungsTyp, stornoErfolgText, stornoFehlermeldung, stornoFrage } from './stornoRegeln';

/** Die Meldung nach dem Storno trägt einen Knopf; so bleibt Zeit, ihn zu treffen. */
export const STORNO_MELDUNG_DAUER_MS = 10000;

export interface DokumentStornierenOptionen {
    /** Dokumentliste neu holen, sobald das Storno durch ist. */
    neuLaden: () => void;
    /** „Neue Rechnung daraus erstellen“ in der Erfolgsmeldung (siehe `useNeueRechnungAusStorno`). */
    neueRechnungAnlegen: (storniert: AusgangsGeschaeftsDokument) => void | Promise<void>;
}

/**
 * Storniert eine gebuchte Rechnung oder Gutschrift: Rückfrage, `POST /api/ausgangs-dokumente/{id}/storno`,
 * Erfolgsmeldung (bei Rechnungen mit „Neue Rechnung daraus erstellen“), die Hinweise des Servers zu
 * betroffenen Schlussrechnungen als eigene Meldungen, danach Liste neu laden.
 */
export function useDokumentStornieren(optionen: DokumentStornierenOptionen) {
    const toast = useToast();
    const confirm = useConfirm();
    // Der Knopf in der Meldung kann Sekunden später kommen: immer die aktuellen Rückrufe nutzen.
    const optionenRef = useRef(optionen);
    useLayoutEffect(() => { optionenRef.current = optionen; });

    const stornieren = useCallback(async (dok: AusgangsGeschaeftsDokument) => {
        if (!await confirm(stornoFrage(dok))) return;
        const istGutschrift = dok.typ === 'GUTSCHRIFT';
        try {
            const res = await fetch(`/api/ausgangs-dokumente/${encodeURIComponent(dok.id)}/storno`, { method: 'POST' });
            if (!res.ok) {
                toast.error(stornoFehlermeldung(await res.text()));
                return;
            }
            const stornoDok: unknown = await res.json();
            const nummer = (stornoDok as { dokumentNummer?: string } | null)?.dokumentNummer ?? '';
            toast.success(stornoErfolgText(istGutschrift, nummer), istRechnungsTyp(dok.typ)
                ? {
                    dauerMs: STORNO_MELDUNG_DAUER_MS,
                    aktion: { label: 'Neue Rechnung daraus erstellen', onClick: () => { void optionenRef.current.neueRechnungAnlegen(dok); } },
                }
                : undefined);
            zeigeStornoHinweise(toast, stornoHinweiseAus(stornoDok));
            zeigeServerHinweis(toast, stornoDok);
            optionenRef.current.neuLaden();
        } catch (e) {
            console.error('Storno fehlgeschlagen:', e);
            toast.error('Stornierung fehlgeschlagen');
        }
    }, [confirm, toast]);

    return { stornieren };
}
