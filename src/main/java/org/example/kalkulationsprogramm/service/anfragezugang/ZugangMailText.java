package org.example.kalkulationsprogramm.service.anfragezugang;

import java.time.Duration;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.example.kalkulationsprogramm.util.EmailHtmlSanitizer;

/** Macht aus dem fremden Mailtext des Dienstes eine Mail, die verschickt werden darf. */
final class ZugangMailText {

    /** Je Schritt beim Mailserver, siehe {@link AnfrageMailVersand.Mail}: Ein Nutzer wartet im Browser. */
    private static final Duration ZEITLIMIT_SOFORT = Duration.ofSeconds(20);
    /**
     * Niemand wartet, dafür wäre ein zu frühes Aufgeben schlimmer: Nimmt ein langsamer Mailserver die Mail doch noch
     * an, ginge sie beim nächsten Versuch doppelt raus.
     */
    private static final Duration ZEITLIMIT_SPAETER = Duration.ofMinutes(2);
    private static final int MAX_BETREFF = 200;
    private static final int MAX_HTML = 100_000;

    private ZugangMailText() {
    }

    /** Leer, wenn Betreff oder Text fehlen, zu lang sind oder nach dem Bereinigen nichts übrig bleibt. */
    static Optional<AnfrageMailVersand.Mail> bereinigt(String empfaenger, ZugangFreigabe.Mail mail) {
        String betreff = DruckTextBegrenzung.begrenze(mail.betreff(), MAX_BETREFF);
        if (betreff == null || mail.html() == null || mail.html().length() > MAX_HTML) {
            return Optional.empty();
        }
        String html = EmailHtmlSanitizer.sanitizeDetailHtml(mail.html());
        return html.isBlank() ? Optional.empty() : Optional.of(new AnfrageMailVersand.Mail(empfaenger, betreff, html).mitZeitlimit(ZEITLIMIT_SOFORT));
    }

    /** Der Text ist schon bereinigt gespeichert. */
    static AnfrageMailVersand.Mail vonWartender(AnfrageZugangMail mail) {
        return new AnfrageMailVersand.Mail(mail.getEmail(), mail.getBetreff(), mail.getHtml())
                .mitZeitlimit(ZEITLIMIT_SPAETER);
    }
}
