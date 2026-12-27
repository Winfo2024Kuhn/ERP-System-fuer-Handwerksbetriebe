package org.example.kalkulationsprogramm.service.emailki.pseudonym;

import org.example.kalkulationsprogramm.service.emailki.pseudonym.Angabe.Geschlecht;
import org.example.kalkulationsprogramm.util.KontaktMuster;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Vergibt je Anfrage lesbare, eindeutige Beispielwerte („Max Mustermann“, „Musterstraße 1“). Steht einer schon im echten
 * Text, kommt der nächste dran. Ohne bekannte Anrede (Herr/Frau) ist der Vorname neutral, damit die KI nicht rät.
 */
final class Beispielwerte {

    private static final List<String> VORSILBEN = List.of("Muster", "Beispiel", "Probe");
    private static final List<String> NACHNAMEN = List.of("mann", "meier", "huber", "berger", "schulz", "hofer");
    private static final List<String> STRASSEN = List.of("straße", "weg", "allee", "gasse");
    private static final List<String> ORTE = List.of("stadt", "dorf", "hausen");
    private static final List<String> FIRMEN = List.of("firma", "betrieb");
    private static final List<String> PROJEKTE = List.of("projekt", "bauvorhaben");
    private static final List<String> MAENNLICH = List.of("Max", "Moritz", "Felix", "Jonas", "Emil", "Anton", "Oskar", "Theo", "Hugo", "Leo");
    private static final List<String> WEIBLICH = List.of("Erika", "Clara", "Lena", "Marie", "Julia", "Nora", "Ida", "Greta", "Frieda", "Emma");
    private static final List<String> NEUTRAL = List.of("Kim", "Robin", "Toni", "Alex", "Chris", "Sascha", "Luca", "Mika", "Jona", "Charlie");

    /** Was nach einem Beispielwert aussieht, auch gebeugt oder abgeleitet („Musterstädter“); siehe {@link Pseudonyme#hatFremdeBeispielwerte}. */
    static final Pattern ERKENNBAR = Pattern.compile("(?:muster|beispiel|probe)(?:m[aä]nn|" + String.join("|", NACHNAMEN) + "|frau|person|"
            + "stra(?:ß|ss)e|str\\.|weg|allee|gasse|" + String.join("|", ORTE) + "|städt|dörf|häuser|ort(?!\\p{L})|" + String.join("|", FIRMEN) + "|" + String.join("|", PROJEKTE)
            + "|kunde)\\p{L}*+|example\\.(?:org|com|net)|(?<!\\d)1234[5-9](?!\\d)|(?<!\\d)01234[ /-]?5678\\d{2}|BSP-\\d++",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private static final Pattern HAUSNUMMER = Pattern.compile("[ \\u00A0]*+\\d.*+$");
    private static final Set<String> ALLE_VORNAMEN = Stream.of(MAENNLICH, WEIBLICH, NEUTRAL).flatMap(List::stream).map(KontaktMuster::klein)
            .collect(Collectors.toUnmodifiableSet());

    private final Predicate<String> imEchtenText;
    private final Set<String> vergeben = new HashSet<>();
    /** Beispiel-Straße je echter Straße, damit „Lindenstraße 12“ und „Lindenstraße“ zusammenpassen. */
    private final Map<String, String> strassen = new HashMap<>();

    Beispielwerte(Predicate<String> imEchtenText) {
        this.imEchtenText = imEchtenText;
    }

    /** @param geschlecht nur für Vornamen; {@code null} = unbekannt */
    String fuer(Angabe angabe, Geschlecht geschlecht) {
        return switch (angabe.art()) {
            case NAME -> freier(angabe.vorname() ? i -> ausListe(vornamen(geschlecht), i) : i -> zusammengesetzt(NACHNAMEN, i));
            case STRASSE -> strasse(angabe.echt());
            case ORT -> freier(i -> zusammengesetzt(ORTE, i));
            case FIRMA -> freier(i -> zusammengesetzt(FIRMEN, i));
            case BAUVORHABEN -> freier(i -> zusammengesetzt(PROJEKTE, i));
            case PLZ -> freier(i -> String.valueOf(12_345 + i));
            case TELEFON -> freier(i -> "01234 " + (567_890 + i));
            case MAIL -> freier(i -> i == 0 ? "max.mustermann@example.org" : "kontakt" + i + "@example.org");
            case IBAN -> freier(i -> "DE00 1234 5678 9000 " + (1000 + i) + " 00");
            case USTID -> freier(i -> "DE" + (123_456_789 + i));
            case NUMMER -> freier(i -> "BSP-" + (1001 + i));
            case LINK -> freier(i -> angabe.echt().toLowerCase(Locale.ROOT).startsWith("mailto:")
                    ? "mailto:link" + (i + 1) + "@example.org" : "https://example.org/link" + (i + 1));
        };
    }

    private String strasse(String echt) {
        Matcher nummer = HAUSNUMMER.matcher(echt);
        String name = nummer.find() ? echt.substring(0, nummer.start()) : echt;
        String beispiel = strassen.computeIfAbsent(Angabe.schluessel(name), s -> freier(i -> zusammengesetzt(STRASSEN, i)));
        return name.equals(echt) ? beispiel : freier(i -> beispiel + " " + (i + 1));
    }

    /** {@code true} für die Vor- und Nachnamen, die diese Klasse vergibt. */
    static boolean istName(String wort) {
        return ALLE_VORNAMEN.contains(KontaktMuster.klein(wort)) || ERKENNBAR.matcher(wort).lookingAt();
    }

    private String freier(IntFunction<String> kandidat) {
        for (int i = 0; ; i++) {
            String wert = kandidat.apply(i);
            if (!vergeben.contains(Angabe.schluessel(wert)) && !imEchtenText.test(wert)) {
                vergeben.add(Angabe.schluessel(wert));
                return wert;
            }
        }
    }

    private static List<String> vornamen(Geschlecht geschlecht) {
        return geschlecht == null ? NEUTRAL : geschlecht == Geschlecht.FRAU ? WEIBLICH : MAENNLICH;
    }

    private static String ausListe(List<String> liste, int i) {
        return i < liste.size() ? liste.get(i) : "Musterperson-" + buchstaben(i - liste.size());
    }

    private static String zusammengesetzt(List<String> endungen, int i) {
        int moeglich = VORSILBEN.size() * endungen.size();
        String wert = VORSILBEN.get(i % VORSILBEN.size()) + endungen.get(i / VORSILBEN.size() % endungen.size());
        return i < moeglich ? wert : wert + "-" + buchstaben(i / moeglich - 1);
    }

    private static String buchstaben(int zahl) {
        String rest = String.valueOf((char) ('a' + zahl % 26));
        return zahl < 26 ? rest : buchstaben(zahl / 26 - 1) + rest;
    }
}
