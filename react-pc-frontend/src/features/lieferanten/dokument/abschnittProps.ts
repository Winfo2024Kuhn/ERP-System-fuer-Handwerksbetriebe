import type { Dispatch, SetStateAction } from 'react';
import type { DokumentFormular, FormularFeld } from './dokumentFormular';

/** Gemeinsame Props der Formular-Abschnitte im Dialog „Dokument bearbeiten“. */
export interface AbschnittProps {
    formular: DokumentFormular;
    setFormular: Dispatch<SetStateAction<DokumentFormular>>;
    /** Formular gesperrt (nicht im Bearbeiten-Modus). */
    gesperrt: boolean;
    /** Fehlermeldungen je Feld aus der letzten Prüfung beim Speichern. */
    fehler: Partial<Record<FormularFeld, string>>;
}
