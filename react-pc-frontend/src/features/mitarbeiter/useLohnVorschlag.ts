import { useAbbrechbareAnfrage } from '../../hooks/useAbbrechbareAnfrage';
import { ladeLohnVorschlag, type LohnMonat, type LohnVorschlag } from './lohnabrechnungApi';

export interface VorschlagAnfrage extends LohnMonat {
    datei: File;
    /** Laufende Nummer der abgelegten PDF: Jede neue PDF fragt neu, auch bei gleichem Namen. */
    dateiNr: number;
}

const ERSATZ = 'Die KI konnte die PDF gerade nicht auslesen. Bitte Seiten und Bruttolohn selbst eintragen.';

/**
 * Fragt die KI nach Seiten und Bruttolohn, sobald eine PDF und ein Mitarbeiter da sind. Eine neue PDF
 * oder ein anderer Mitarbeiter bricht die laufende Anfrage ab; späte Antworten werden verworfen.
 * Monat und Jahr gehen mit, lösen aber keine neue Anfrage aus. Fehler: Toast und `fehler` als Hinweis.
 */
export function useLohnVorschlag(anfrage: VorschlagAnfrage | null, onErgebnis: (v: LohnVorschlag) => void) {
    const schluessel = anfrage ? `${anfrage.dateiNr}|${anfrage.mitarbeiterId}` : null;
    // Ohne Anfrage ist der Schlüssel null, der Lader wird dann nie aufgerufen.
    const lade = (signal: AbortSignal) => (anfrage ? ladeLohnVorschlag(anfrage, signal) : Promise.reject(new Error(ERSATZ)));
    return useAbbrechbareAnfrage(schluessel, lade, onErgebnis, ERSATZ);
}
