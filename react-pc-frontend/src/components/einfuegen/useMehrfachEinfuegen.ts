import { useCallback, useMemo, useState } from 'react';

/** Was ein Auswahlfenster zum mehrfachen Einfügen braucht. */
export interface MehrfachEinfuegenStand {
    /** Wie oft der Eintrag mit diesem Schlüssel in dieser Sitzung eingefügt wurde. */
    anzahlVon: (schluessel: string) => number;
    gesamt: number;
    /** Letzte Ansage für Screenreader, z. B. „Leistung „…“ eingefügt“. */
    ansage: string;
    /** Schließt das Fenster („Fertig“, X, Escape). */
    onFertig: () => void;
}

/**
 * Zählt, was aus einem offenen Auswahlfenster eingefügt wurde. Das Fenster
 * bleibt nach jedem Einfügen offen; die Zähler zeigen am Eintrag und im Fuß,
 * was schon im Dokument steht.
 */
export function useMehrfachEinfuegen() {
    const [zaehler, setZaehler] = useState<ReadonlyMap<string, number>>(() => new Map());
    const [ansage, setAnsage] = useState('');

    const melde = useCallback((schluessel: string, text: string) => {
        setZaehler(vorher => new Map(vorher).set(schluessel, (vorher.get(schluessel) ?? 0) + 1));
        setAnsage(text);
    }, []);

    const zuruecksetzen = useCallback(() => {
        setZaehler(new Map());
        setAnsage('');
    }, []);

    const anzahlVon = useCallback((schluessel: string) => zaehler.get(schluessel) ?? 0, [zaehler]);
    const gesamt = useMemo(() => [...zaehler.values()].reduce((a, b) => a + b, 0), [zaehler]);

    return { melde, zuruecksetzen, anzahlVon, gesamt, ansage };
}

/**
 * Doppelklick-Schutz: Der zweite Klick eines Doppelklicks (`detail` 2) fügt
 * nicht noch einmal ein. Wer bewusst zweimal will, klickt zweimal mit Pause
 * und sieht dann „2× eingefügt“. Tastatur (Enter/Leertaste) hat `detail` 0.
 */
export function istErsterKlick(ereignis: { detail: number }): boolean {
    return ereignis.detail <= 1;
}
