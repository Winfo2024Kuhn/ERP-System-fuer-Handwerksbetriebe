package org.example.kalkulationsprogramm.service;

import java.util.Locale;
import java.util.regex.Pattern;

import org.example.kalkulationsprogramm.domain.Email;

import jakarta.mail.Address;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;

/**
 * Gehört eine abgerufene Nachricht zu einer gespeicherten Mail? Die Message-ID allein reicht
 * nicht: Sonst könnte ein Externer eine fremde Message-ID wiederverwenden und die Original-Mail in
 * einem anderen Postfach sichtbar machen. Deshalb müssen auch Absender-Adresse und Betreff passen.
 * Genutzt beim Abruf (Mail in einem weiteren Postfach) und beim Spam-Abgleich auf dem Server.
 * Rein, ohne Spring.
 */
public final class EmailWiedererkennung {

    /** Possessiv – kein Backtracking (ReDoS). */
    private static final Pattern WEISSRAUM = Pattern.compile("\\s++");

    private EmailWiedererkennung() {
    }

    /**
     * Gehört die abgerufene Nachricht zur gespeicherten Mail? Absender-Adresse und Betreff müssen
     * übereinstimmen – ohne Rücksicht auf Groß-/Kleinschreibung, Leerzeichen und einen
     * Anzeigenamen („Max Mustermann &lt;max@example.com&gt;“).
     */
    static boolean passtZurGespeichertenMail(Email gespeichert, Message msg) throws MessagingException {
        return passtZu(gespeichert.getFromAddress(), gespeichert.getSubject(), msg);
    }

    /**
     * Gleicher Absender und gleicher Betreff wie gespeichert – Schutz gegen eine fremde Mail,
     * die eine bekannte Message-ID wiederverwendet. Auch für den Spam-Abgleich.
     */
    public static boolean passtZu(String gespeicherterAbsender, String gespeicherterBetreff, Message msg)
            throws MessagingException {
        String absender = null;
        Address[] von = msg.getFrom();
        if (von != null && von.length > 0 && von[0] != null) {
            absender = von[0] instanceof InternetAddress ia ? ia.getAddress() : von[0].toString();
        }
        return normalisierteAdresse(absender).equals(normalisierteAdresse(gespeicherterAbsender))
                && normalisierterBetreff(msg.getSubject()).equals(normalisierterBetreff(gespeicherterBetreff));
    }

    /** Nackte Adresse in Kleinbuchstaben; aus „Name &lt;adresse&gt;“ wird „adresse“. */
    static String normalisierteAdresse(String adresse) {
        if (adresse == null) {
            return "";
        }
        String wert = adresse.trim();
        int auf = wert.lastIndexOf('<');
        int zu = wert.lastIndexOf('>');
        if (auf >= 0 && zu > auf) {
            wert = wert.substring(auf + 1, zu);
        }
        return wert.trim().toLowerCase(Locale.ROOT);
    }

    /** Betreff ohne Rücksicht auf Groß-/Kleinschreibung und Leerzeichen-Folgen (Header-Faltung). */
    static String normalisierterBetreff(String betreff) {
        if (betreff == null) {
            return "";
        }
        return WEISSRAUM.matcher(betreff.trim()).replaceAll(" ").toLowerCase(Locale.ROOT);
    }
}
