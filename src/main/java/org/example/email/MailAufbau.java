package org.example.email;

import java.nio.charset.StandardCharsets;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;

/**
 * Gemeinsamer Aufbau jeder HTML-Mail, die das ERP verschickt:
 *
 * <pre>
 * multipart/mixed
 *   multipart/alternative
 *     text/plain              ({@link MailTextfassung})
 *     multipart/related
 *       text/html
 *       Inline-Bilder         ({@code cid:})
 *   Anhänge
 * </pre>
 *
 * <p>Die Textfassung steht zuerst, denn Mailprogramme zeigen die letzte Fassung, die sie darstellen können
 * (RFC 2046, 5.1.4). Ohne sie werten Spamfilter die Mail schlechter, und reine Text-Programme zeigen nichts
 * Brauchbares.</p>
 */
public final class MailAufbau {

    private MailAufbau() {
    }

    /**
     * Hängt Text und HTML an {@code mixed}. Im HTML eingebettete {@code data:}-Bilder (z. B. aus der Signatur) gehen
     * als Inline-Anhang mit.
     *
     * @param html darf {@code null} oder leer sein
     * @return der {@code related}-Teil für weitere Bilder, auf die das HTML mit {@code cid:} verweist
     */
    public static MimeMultipart fuegeInhaltHinzu(MimeMultipart mixed, String html) throws MessagingException {
        MimeBodyPart text = new MimeBodyPart();
        text.setText(MailTextfassung.aus(html), StandardCharsets.UTF_8.name(), "plain");

        MimeMultipart related = new MimeMultipart("related");
        EingebetteteBilder.fuegeHtmlHinzu(related, html);

        MimeMultipart alternative = new MimeMultipart("alternative");
        alternative.addBodyPart(text);
        alternative.addBodyPart(huelle(related));
        mixed.addBodyPart(huelle(alternative));
        return related;
    }

    private static MimeBodyPart huelle(MimeMultipart inhalt) throws MessagingException {
        MimeBodyPart huelle = new MimeBodyPart();
        huelle.setContent(inhalt);
        return huelle;
    }
}
