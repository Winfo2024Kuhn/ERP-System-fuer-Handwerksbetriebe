import { useCallback } from 'react';
import type { EditorKontext } from '../../components/dokument/staende/standFormat';
import { oeffneDokumentImEditor } from './dokumentOeffnen';
import { useDokumentStornieren } from './useDokumentStornieren';
import { useNeueRechnungAusStorno } from './useNeueRechnungAusStorno';

export interface StornoAktionenOptionen {
    kontext: EditorKontext;
    neuLaden: () => void;
}

/**
 * Alles rund um Storno für eine Dokumentliste (Projekt, Anfrage): Stornieren, aus einer
 * stornierten Rechnung eine neue anlegen und Dokumente im Editor öffnen.
 * Die Erfolgsmeldung des Stornos nutzt dasselbe Anlegen wie der Menüeintrag.
 */
export function useStornoAktionen({ kontext, neuLaden }: StornoAktionenOptionen) {
    const neueRechnung = useNeueRechnungAusStorno({ kontext, neuLaden });
    const { stornieren } = useDokumentStornieren({ neuLaden, neueRechnungAnlegen: neueRechnung.anlegen });
    const { projektId, anfrageId } = kontext;
    const oeffnen = useCallback((dokumentId: number) => {
        oeffneDokumentImEditor(dokumentId, { projektId, anfrageId });
    }, [projektId, anfrageId]);

    return {
        stornieren,
        neueRechnungAnlegen: neueRechnung.anlegen,
        neueRechnungLaeuftFuer: neueRechnung.laeuftFuer,
        oeffnen,
    };
}
