import { useEffect } from 'react';
import { apiAnfrage } from '../../../lib/apiFehler';
import { useAbbrechbareAnfrage } from '../../../hooks/useAbbrechbareAnfrage';
import { istXmlDatei } from './erechnungRegeln';

const VORSCHAU_FEHLER = 'Die Lesefassung konnte nicht erzeugt werden.';

/** Stand der Lesefassungs-Vorschau; `aktiv` = die gewählte Datei ist eine XML. */
export interface LesefassungStand {
    aktiv: boolean;
    laedt: boolean;
    /** Selbst erzeugte Blob-Adresse des PDF, solange die Vorschau gilt. */
    url: string | null;
    fehler: string | null;
}

// Jede gewählte Datei bekommt eine eigene Nummer: Dieselbe Datei noch einmal gewählt fragt neu.
const dateiNummern = new WeakMap<File, number>();
let naechsteNummer = 1;
function nummerVon(datei: File): number {
    let nummer = dateiNummern.get(datei);
    if (nummer === undefined) {
        nummer = naechsteNummer++;
        dateiNummern.set(datei, nummer);
    }
    return nummer;
}

const nichts = () => undefined;

/**
 * Vorschau einer XML-Rechnung vor dem Speichern: schickt die Datei an den Server, der daraus eine
 * Lesefassung (PDF) erzeugt, ohne etwas zu speichern. Eine neue Datei oder `datei = null` (Dialog zu)
 * bricht ab, späte Antworten werden verworfen, die Blob-Adresse wird wieder freigegeben.
 * Fehler gehen mit der Meldung des Servers als Toast hinaus.
 */
export function useLesefassungVorschau(lieferantId: number | string, datei: File | null): LesefassungStand {
    const xml = datei && istXmlDatei(datei) ? datei : null;
    const schluessel = xml ? `${lieferantId}|${nummerVon(xml)}` : null;

    const lade = async (signal: AbortSignal) => {
        const daten = new FormData();
        daten.append('datei', xml as File);
        const res = await apiAnfrage(`/api/lieferanten/${encodeURIComponent(lieferantId)}/dokumente/lesefassung`,
            { method: 'POST', body: daten, signal }, VORSCHAU_FEHLER);
        const inhalt = await res.blob();
        // Inzwischen abgebrochen: keine Adresse anlegen, die niemand mehr freigibt.
        signal.throwIfAborted();
        // Typ immer setzen: Ohne „application/pdf“ zeigt der Browser keine Vorschau.
        return URL.createObjectURL(new Blob([inhalt], { type: 'application/pdf' }));
    };
    const { laedt, ergebnis: url, fehler } = useAbbrechbareAnfrage(schluessel, lade, nichts, VORSCHAU_FEHLER);

    // Adresse freigeben, sobald sie ersetzt wird oder der Dialog schließt.
    useEffect(() => {
        if (!url) return;
        return () => URL.revokeObjectURL(url);
    }, [url]);

    return { aktiv: xml !== null, laedt, url, fehler };
}
