import { useCallback, useLayoutEffect, useRef } from 'react';
import { useToast } from '../../components/ui/toast';
import { PAPIERKORB_URL, ZURUECKHOLEN_FEHLER, ZURUECKHOLEN_URL, sendeBloecke } from './emailPapierkorbApi';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { nichtMehrImPapierkorbText, papierkorbText, schonImPapierkorbText, zurueckText } from './emailLoeschen';

export interface EmailLoeschenOptionen {
    /** Mails sofort aus Liste und Auswahl nehmen (vor der Antwort des Servers). */
    ausblenden: (ids: number[]) => void;
    /** Nach Fehler oder „Rückgängig“: diese Mails wieder zulassen, Liste und Zähler neu holen. */
    neuLaden: (ids: number[]) => void;
    /** Nach erfolgreichem Löschen: Zähler und Zwischenspeicher auffrischen. */
    geaendert: () => void;
}

/**
 * Löschen im E-Mail-Center.
 *
 * Außerhalb des Papierkorbs ohne Rückfrage: Die Mails wandern sofort in den Papierkorb
 * (`POST /api/emails/papierkorb`), die Meldung bietet „Rückgängig“ an und holt dieselben
 * Mails per `POST /api/emails/papierkorb/zurueckholen` in ihren Ursprungsordner zurück.
 * Endgültig gelöscht wird nie: Im Papierkorb gibt es nur „Wiederherstellen“, das denselben
 * Zurückholen-Endpunkt nutzt wie „Rückgängig“.
 */
export function useEmailLoeschen(optionen: EmailLoeschenOptionen) {
    const toast = useToast();
    // „Rückgängig“ kann Sekunden später kommen: immer die aktuellen Rückrufe nutzen.
    const optionenRef = useRef(optionen);
    useLayoutEffect(() => { optionenRef.current = optionen; });

    const zurueckholen = useCallback(async (ids: number[]) => {
        const { erledigt, anzahl, meldung } = await sendeBloecke(ZURUECKHOLEN_URL, ids, ZURUECKHOLEN_FEHLER, 'zurueckgeholt');
        if (erledigt.length > 0) {
            toast.info(anzahl > 0 ? zurueckText(anzahl) : nichtMehrImPapierkorbText(erledigt.length));
            if (anzahl > 0) optionenRef.current.neuLaden(erledigt);
        }
        if (meldung) toast.error(meldung);
    }, [toast]);

    const inPapierkorb = useCallback(async (ids: number[]) => {
        optionenRef.current.ausblenden(ids);
        const ersatz = ids.length === 1 ? 'E-Mail konnte nicht in den Papierkorb gelegt werden.'
            : 'E-Mails konnten nicht in den Papierkorb gelegt werden.';
        const { erledigt, anzahl, meldung } = await sendeBloecke(PAPIERKORB_URL, ids, ersatz, 'verschoben');
        const geschafft = new Set(erledigt);
        const offen = ids.filter(id => !geschafft.has(id));
        if (offen.length > 0) optionenRef.current.neuLaden(offen);
        if (erledigt.length > 0 && anzahl === 0) {
            // Nichts bewegt: kein „Rückgängig“, das ins Leere zeigt; die Mails tauchen wieder auf.
            optionenRef.current.neuLaden(erledigt);
            toast.info(schonImPapierkorbText(erledigt.length));
        } else if (erledigt.length > 0) {
            optionenRef.current.geaendert();
            toast.success(papierkorbText(anzahl), {
                aktion: { label: 'Rückgängig', onClick: () => { void zurueckholen(erledigt); } },
                dauerMs: RUECKGAENGIG_MS,
            });
        }
        if (meldung) toast.error(meldung);
    }, [toast, zurueckholen]);

    /**
     * „Wiederherstellen“ im Papierkorb: holt die Mails in ihren Ursprungsordner zurück (Spam bleibt Spam).
     * Sie verschwinden sofort aus der Liste; was der Server nicht zurückholt, taucht wieder auf.
     */
    const wiederherstellen = useCallback(async (ids: number[]) => {
        if (ids.length === 0) return;
        optionenRef.current.ausblenden(ids);
        const { erledigt, anzahl, meldung } = await sendeBloecke(ZURUECKHOLEN_URL, ids, ZURUECKHOLEN_FEHLER, 'zurueckgeholt');
        const geschafft = new Set(erledigt);
        const offen = ids.filter(id => !geschafft.has(id));
        if (offen.length > 0) optionenRef.current.neuLaden(offen);
        if (erledigt.length > 0 && anzahl === 0) {
            optionenRef.current.neuLaden(erledigt);
            toast.info(nichtMehrImPapierkorbText(erledigt.length));
        } else if (erledigt.length > 0) {
            optionenRef.current.geaendert();
            toast.info(zurueckText(anzahl));
        }
        if (meldung) toast.error(meldung);
    }, [toast]);

    /** In den Papierkorb mit „Rückgängig“; leere Auswahl tut nichts. */
    const loeschen = useCallback(async (ids: number[]) => {
        if (ids.length > 0) await inPapierkorb(ids);
    }, [inPapierkorb]);

    return { loeschen, wiederherstellen };
}
