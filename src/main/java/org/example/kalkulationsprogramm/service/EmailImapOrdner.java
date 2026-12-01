package org.example.kalkulationsprogramm.service;

import java.util.List;

/**
 * IMAP-Ordner, die der Abruf liest und in denen das endgültige Löschen eine Mail sucht. Das
 * Hauptpostfach hat zusätzlich die alten Archiv-Unterordner; weitere Postfächer (max@,
 * rechnungen@ …) nur Posteingang und Gesendet. Nicht vorhandene Ordner werden übersprungen – die
 * Namen decken T-Online, Hetzner und Co. ab.
 */
final class EmailImapOrdner {

    /** IMAP-Ordner für eingehende E-Mails im Hauptpostfach. */
    private static final List<String> EINGANG_HAUPTPOSTFACH = List.of(
            "INBOX",
            "INBOX.Archives (2).Eingangsanfragen",
            "INBOX.Archives (2).Eingangs Ab's",
            "INBOX.Archives (2).Eingangsrechnungen",
            "INBOX.Archives (2).Gedruckte Eingangsrechnungen",
            "INBOX.Archives (2).Werkstoffzeugnisse");

    /** IMAP-Ordner für ausgehende E-Mails im Hauptpostfach. */
    private static final List<String> GESENDET_HAUPTPOSTFACH = List.of(
            "INBOX.Sent",
            "INBOX.Sent Items");

    private static final List<String> EINGANG_WEITERE = List.of("INBOX");
    private static final List<String> GESENDET_WEITERE = List.of(
            "INBOX.Sent",
            "INBOX.Sent Items",
            "Sent",
            "INBOX.Gesendet",
            "Gesendet");

    private EmailImapOrdner() {
    }

    static List<String> eingang(boolean hauptpostfach) {
        return hauptpostfach ? EINGANG_HAUPTPOSTFACH : EINGANG_WEITERE;
    }

    static List<String> gesendet(boolean hauptpostfach) {
        return hauptpostfach ? GESENDET_HAUPTPOSTFACH : GESENDET_WEITERE;
    }
}
