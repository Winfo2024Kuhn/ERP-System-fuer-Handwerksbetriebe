package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Art;
import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Schlussprüfung nach dem Austausch: vergleicht nur Buchstaben und Ziffern und findet so auch einen Rest, den jemand ganz
 * anders gegliedert hat („Stahlwerk-Nordheim“, „0931 · 12 34 56“). Gesucht wird nur, was lang genug ist, um nicht zufällig in einem
 * Preis oder Satz vorzukommen. Nummern, Mailadressen und Links fehlen bewusst: Dort sind ähnliche Werte verschiedene Werte.
 */
final class Restsuche {

    /** @param angabe der bekannte Wert, der an dieser Stelle noch steht */
    record Rest(int start, int ende, Angabe angabe) {
    }

    private static final int MIN_SCHLUESSEL = 6;
    private static final int MAX_LUECKE = 4;
    private static final Pattern NUR_WORTTRENNER = Pattern.compile("[\\p{L}\\p{N}\\p{M}\\s\\u00A0_&'’\\u2010-\\u2015-]++");
    private static final Pattern KEIN_SATZENDE = Pattern.compile("[^!?;:]++");
    private static final Pattern HAT_TRENNER = Pattern.compile("[^\\p{L}\\p{N}]");

    private final StringBuilder zeichen = new StringBuilder();
    private final List<Integer> stellen = new ArrayList<>();
    private final String text;

    private Restsuche(String text) {
        this.text = text;
        String klein = KontaktMuster.klein(text);
        for (int i = 0; i < klein.length(); i++) {
            char c = klein.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                String umschrift = Angabe.umschrift(String.valueOf(c));
                zeichen.append(umschrift);
                for (int j = 0; j < umschrift.length(); j++) {
                    stellen.add(i);
                }
            }
        }
    }

    /** Reste in Textreihenfolge, ohne Überschneidung. */
    static List<Rest> suche(String text, Collection<Angabe> bekannt) {
        List<Rest> reste = new ArrayList<>();
        Restsuche suche = new Restsuche(text);
        for (Angabe angabe : bekannt) {
            for (String schluessel : schluessel(angabe)) {
                suche.finde(schluessel, angabe, reste);
            }
        }
        reste.sort((a, b) -> a.start() != b.start() ? Integer.compare(a.start(), b.start()) : Integer.compare(b.ende(), a.ende()));
        List<Rest> eindeutig = new ArrayList<>();
        for (Rest rest : reste) {
            if (eindeutig.isEmpty() || eindeutig.getLast().ende() <= rest.start()) {
                eindeutig.add(rest);
            }
        }
        return eindeutig;
    }

    private static Set<String> schluessel(Angabe angabe) {
        String nur = HAT_TRENNER.matcher(Angabe.umschrift(KontaktMuster.klein(angabe.echt()))).replaceAll("");
        boolean geeignet = switch (angabe.art()) {
            case FIRMA, BAUVORHABEN -> HAT_TRENNER.matcher(angabe.echt()).find();
            case STRASSE -> nur.chars().anyMatch(Character::isDigit);
            case TELEFON -> nur.startsWith("0") || angabe.echt().startsWith("+");
            case IBAN, USTID -> true;
            default -> false;
        };
        if (!geeignet || nur.length() < MIN_SCHLUESSEL) {
            return Set.of();
        }
        Set<String> alle = new LinkedHashSet<>(List.of(nur));
        if (angabe.art() == Art.STRASSE) {
            String kurz = nur.replace("strasse", "str");
            alle.add(kurz);
            alle.add(kurz.replace("str", "strasse"));
        }
        return alle;
    }

    private void finde(String schluessel, Angabe angabe, List<Rest> reste) {
        for (int i = zeichen.indexOf(schluessel); i >= 0; i = zeichen.indexOf(schluessel, i + 1)) {
            int start = stellen.get(i);
            int ende = stellen.get(i + schluessel.length() - 1) + 1;
            if (grenze(start - 1) && grenze(ende) && zusammen(i, schluessel.length()) && passt(angabe.art(), text.substring(start, ende))) {
                reste.add(new Rest(start, ende, angabe));
            }
        }
    }

    private boolean grenze(int stelle) {
        return stelle < 0 || stelle >= text.length() || !Character.isLetterOrDigit(text.charAt(stelle));
    }

    private boolean zusammen(int von, int laenge) {
        for (int i = von + 1; i < von + laenge; i++) {
            if (stellen.get(i) - stellen.get(i - 1) > MAX_LUECKE) {
                return false;
            }
        }
        return true;
    }

    /** Firma und Bauvorhaben dürfen kein zusammengesetztes Alltagswort und nicht zwei Sätze treffen. */
    private static boolean passt(Art art, String gefunden) {
        if (art == Art.FIRMA || art == Art.BAUVORHABEN) {
            return HAT_TRENNER.matcher(gefunden).find() && NUR_WORTTRENNER.matcher(gefunden).matches();
        }
        return KEIN_SATZENDE.matcher(gefunden).matches();
    }
}
