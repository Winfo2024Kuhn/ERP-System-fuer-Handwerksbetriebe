package org.example.email;

import java.util.Locale;

/**
 * Das Ziel eines Links, so wie es in der Textfassung einer Mail steht ({@link MailTextfassung}): Webadresse,
 * E-Mail-Adresse (aus {@code mailto:}, ohne Betreff und Text) oder Telefonnummer (aus {@code tel:}).
 */
record MailLinkziel(Art art, String adresse) {

    enum Art { WEB, MAIL, TELEFON }

    /** @return {@code null} bei allem, was gelesen nichts nützt oder gefährlich ist (Sprungmarken, cid, data, javascript …) */
    static MailLinkziel aus(String href) {
        String ziel = href.strip().replace(" ", "%20").replaceAll("\\s", "");
        String klein = ziel.toLowerCase(Locale.ROOT);
        if (klein.startsWith("https://") || klein.startsWith("http://")) {
            return new MailLinkziel(Art.WEB, ziel);
        }
        if (klein.startsWith("mailto:")) {
            int angaben = ziel.indexOf('?');
            return mitAdresse(Art.MAIL, ziel.substring("mailto:".length(), angaben < 0 ? ziel.length() : angaben));
        }
        return klein.startsWith("tel:") ? mitAdresse(Art.TELEFON, ziel.substring("tel:".length())) : null;
    }

    private static MailLinkziel mitAdresse(Art art, String kodiert) {
        String adresse = kodiert.replace("%20", " ").replace("%40", "@").replaceAll("%2[Bb]", "+").strip();
        return adresse.isEmpty() ? null : new MailLinkziel(art, adresse);
    }

    /** @return ob der Linktext das Ziel schon nennt, es also nicht noch einmal dahinter stehen muss */
    boolean stehtIn(String linktext) {
        return switch (art) {
            case WEB -> kurzform(linktext).equals(kurzform(adresse));
            case MAIL -> linktext.toLowerCase(Locale.ROOT).contains(adresse.toLowerCase(Locale.ROOT));
            case TELEFON -> rufnummer(linktext).equals(rufnummer(adresse));
        };
    }

    /** Ohne Protokoll, „www.“ und Schrägstrich am Ende. */
    private static String kurzform(String adresse) {
        String kurz = adresse.toLowerCase(Locale.ROOT);
        for (String vorsatz : new String[] { "https://", "http://", "www." }) {
            kurz = kurz.startsWith(vorsatz) ? kurz.substring(vorsatz.length()) : kurz;
        }
        return kurz.endsWith("/") ? kurz.substring(0, kurz.length() - 1) : kurz;
    }

    /** Nur die Ziffern, deutsche Vorwahl +49/0049 als 0: „+49 (0) 931 / 12“ und „0931 12“ sind dieselbe Nummer. */
    private static String rufnummer(String text) {
        String ziffern = text.replace("(0)", "").replaceAll("[^0-9+]", "");
        for (String vorwahl : new String[] { "+49", "0049" }) {
            if (ziffern.startsWith(vorwahl)) {
                return "0" + ziffern.substring(vorwahl.length());
            }
        }
        return ziffern;
    }
}
