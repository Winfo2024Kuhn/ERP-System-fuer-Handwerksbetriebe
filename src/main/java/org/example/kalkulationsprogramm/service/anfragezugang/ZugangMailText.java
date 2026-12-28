package org.example.kalkulationsprogramm.service.anfragezugang;

import java.util.Optional;

import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.example.kalkulationsprogramm.util.DruckTextBegrenzung;
import org.example.kalkulationsprogramm.util.EmailHtmlSanitizer;

/** Macht aus dem fremden Mailtext des Dienstes eine Mail, die verschickt werden darf. */
final class ZugangMailText {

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
        return html.isBlank() ? Optional.empty() : Optional.of(new AnfrageMailVersand.Mail(empfaenger, betreff, html));
    }
}
