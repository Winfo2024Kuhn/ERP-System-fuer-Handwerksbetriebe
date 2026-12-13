package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Was der Import über die Nachricht weiß, aber nicht an der Mail speichert.
 *
 * @param abmeldeKopf Kopfzeile {@code List-Unsubscribe} vorhanden und Absender-Domain gehört keinem
 *                    Lieferanten (Newsletter-Merkmal)
 */
public record ImportHinweise(boolean abmeldeKopf) {

    /** Ohne Wissen aus der Nachricht (Nachlauf über gespeicherte Mails). */
    public static final ImportHinweise KEINE = new ImportHinweise(false);
}
