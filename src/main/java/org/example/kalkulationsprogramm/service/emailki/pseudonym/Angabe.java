package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.regex.Pattern;

/**
 * Ein Wert, den die KI nicht sehen soll.
 *
 * @param echt    der Wert; zurück in die Mail kommt die Schreibweise, die dort stand ({@link Pseudonyme})
 * @param gruppe  gleiche Zahl = gleiche Person (Vor- und Nachname)
 * @param vorname nur bei {@link Art#NAME}: bekommt einen Beispiel-Vornamen
 */
record Angabe(Art art, String echt, int gruppe, boolean vorname) {

    enum Art {
        NAME(true), ORT(true), FIRMA(true), BAUVORHABEN(true), PLZ(false), STRASSE(false), TELEFON(false), MAIL(false), IBAN(false),
        USTID(false), NUMMER(false), LINK(false);

        /** Kann im Satz ein „s“ bekommen („Mustermanns Balkon“). */
        final boolean beugbar;

        Art(boolean beugbar) {
            this.beugbar = beugbar;
        }

        /** Ziffernfolgen, die jeder anders gliedert. */
        boolean freiGegliedert() {
            return this == TELEFON || this == IBAN || this == USTID;
        }
    }

    enum Geschlecht {
        HERR, FRAU
    }

    private static final Pattern NICHT_WORT = Pattern.compile("[^\\p{L}\\p{N}]++");
    private static final Pattern STRICHE = Pattern.compile("[\\u2010-\\u2015]");

    String schluessel() {
        return schluessel(echt);
    }

    /** Gleicher Schlüssel = gleicher Name oder Ort, egal wie geschrieben: Groß/Klein, Umlaute, ß, Trennzeichen, „str.“. */
    static String schluessel(String text) {
        return NICHT_WORT.matcher(umschrift(KontaktMuster.klein(text)).replace("strasse", "str")).replaceAll("");
    }

    /**
     * Schlüssel fürs Verzeichnis, je Art so genau wie nötig: Bei Links zählt jedes Zeichen, bei Mailadressen alles außer
     * Groß/Klein, bei Nummern auch die Trennzeichen (RE-2026-111 ist nicht RE-2026-11-1).
     */
    static String schluessel(Art art, String text) {
        return switch (art) {
            case LINK -> "L" + text;
            case MAIL -> "M" + KontaktMuster.klein(text);
            case NUMMER -> "N" + KontaktMuster.LEERRAUM.matcher(STRICHE.matcher(umschrift(KontaktMuster.klein(text))).replaceAll("-")).replaceAll("");
            case TELEFON, IBAN, USTID -> "T" + (text.startsWith("+") ? "+" : "") + schluessel(text);
            default -> "W" + schluessel(text);
        };
    }

    static String umschrift(String klein) {
        return klein.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
    }
}
