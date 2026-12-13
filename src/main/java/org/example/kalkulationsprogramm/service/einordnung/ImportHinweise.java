package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Was der Import über die Nachricht weiß, aber nicht an der Mail speichert.
 *
 * @param abmeldeKopf  Kopfzeile {@code List-Unsubscribe} vorhanden und Absender-Domain gehört keinem
 *                     Lieferanten (Newsletter-Merkmal)
 * @param anbieterSpam der Mail-Anbieter hat die Mail als Spam gekennzeichnet ({@link AnbieterSpamKopfzeilen})
 * @param neuImportiert die Mail kommt gerade frisch vom Mailserver: Nur dann darf die KI eine unklare Mail
 *                     nachprüfen – nie für Altbestand im Nachlauf (Kosten, Datenschutz)
 * @param altbestand   der Mailserver hat die Mail vor mehr als {@link SpamPruefer#ALTBESTAND_AB_TAGEN}
 *                     Tagen empfangen (IMAP-Empfangszeit, nicht die Date-Kopfzeile des Absenders) –
 *                     typisch beim Erstabruf eines neuen Postfachs
 */
public record ImportHinweise(boolean abmeldeKopf, boolean anbieterSpam, boolean neuImportiert,
        boolean altbestand) {

    /** Ohne Wissen aus der Nachricht (Nachlauf über gespeicherte Mails), ohne KI-Prüfung. */
    public static final ImportHinweise KEINE = new ImportHinweise(false, false, false, false);
}
