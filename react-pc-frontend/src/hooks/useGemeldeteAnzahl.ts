import { useCallback, useState } from 'react';

/**
 * Zahl an einem Reiter, der seine Liste selbst lädt (Ansprechpartner, Bankverbindungen):
 * zuerst vom Server (Detaildaten), nach Anlegen oder Löschen die Zahl, die der Reiter
 * meldet. Sie gilt nur für den Datensatz und Ladestand (`schluessel`), für den sie
 * gemeldet wurde.
 */
export function useGemeldeteAnzahl(schluessel: string, vomServer: number | undefined) {
    const [gemeldet, setGemeldet] = useState<{ fuer: string; anzahl: number } | null>(null);
    const melden = useCallback((anzahl: number) => setGemeldet({ fuer: schluessel, anzahl }), [schluessel]);
    return { anzahl: gemeldet?.fuer === schluessel ? gemeldet.anzahl : vomServer ?? 0, melden };
}
