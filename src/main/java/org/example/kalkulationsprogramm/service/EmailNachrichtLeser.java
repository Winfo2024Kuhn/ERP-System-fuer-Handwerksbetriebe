package org.example.kalkulationsprogramm.service;

import java.io.IOException;

import org.example.kalkulationsprogramm.domain.Email;

import jakarta.mail.Address;
import jakarta.mail.BodyPart;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Part;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMultipart;

/**
 * Liest Kopfzeilen, Adressen und den Text einer abgerufenen Nachricht (Klartext und HTML, auch
 * verschachtelt in Multiparts). Anhänge speichert {@link EmailAnhangSpeicher}. Rein, ohne Spring
 * und ohne Datenbank.
 */
final class EmailNachrichtLeser {

    private EmailNachrichtLeser() {
    }

    /** Erster Wert einer Kopfzeile; {@code null}, wenn es sie nicht gibt. */
    static String firstHeader(Message msg, String name) {
        try {
            String[] values = msg.getHeader(name);
            return (values != null && values.length > 0) ? values[0] : null;
        } catch (MessagingException e) {
            return null;
        }
    }

    /**
     * Alle Werte einer Kopfzeile, mit Zeilenumbruch verbunden. Authentication-Results kann mehrfach
     * vorkommen (jeder Mailserver hängt seine an).
     */
    static String joinHeaders(Message msg, String name) {
        try {
            String[] values = msg.getHeader(name);
            if (values == null || values.length == 0) {
                return null;
            }
            return String.join("\n", values);
        } catch (MessagingException e) {
            return null;
        }
    }

    /** Nackte Adressen, mit Komma getrennt; {@code null} ohne Adressen. */
    static String extractAddresses(Address[] addresses) {
        if (addresses == null || addresses.length == 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < addresses.length; i++) {
            if (i > 0)
                sb.append(", ");
            if (addresses[i] instanceof InternetAddress ia) {
                sb.append(ia.getAddress());
            } else {
                sb.append(addresses[i].toString());
            }
        }
        return sb.toString();
    }

    /** Übernimmt Klartext und HTML der Nachricht in die Mail (jeweils der erste Fund). */
    static void extractBody(Message msg, Email email) throws MessagingException, IOException {
        Object content = msg.getContent();

        if (content instanceof String text) {
            // Einfacher Text
            if (msg.isMimeType("text/html")) {
                email.setHtmlBody(text);
            } else {
                email.setBody(text);
            }
        } else if (content instanceof MimeMultipart multipart) {
            extractBodyFromMultipart(multipart, email);
        }
    }

    private static void extractBodyFromMultipart(MimeMultipart multipart, Email email)
            throws MessagingException, IOException {
        for (int i = 0; i < multipart.getCount(); i++) {
            BodyPart part = multipart.getBodyPart(i);
            String disposition = part.getDisposition();

            // Inline-Content (nicht Attachments)
            if (disposition == null || disposition.equalsIgnoreCase(Part.INLINE)) {
                if (part.isMimeType("text/plain") && email.getBody() == null) {
                    email.setBody((String) part.getContent());
                } else if (part.isMimeType("text/html") && email.getHtmlBody() == null) {
                    email.setHtmlBody((String) part.getContent());
                } else if (part.getContent() instanceof MimeMultipart nested) {
                    extractBodyFromMultipart(nested, email);
                }
            }
        }
    }
}
