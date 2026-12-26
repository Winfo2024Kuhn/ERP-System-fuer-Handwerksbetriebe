package org.example.kalkulationsprogramm.service.signatur;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;

/**
 * Baut das Suchmuster für {@link SignaturKiMaskierung}: E-Mail-Adressen, Nummern und die Firmenangaben aus dem Formular,
 * auch anders geschrieben (Großbuchstaben, geschützte Leerzeichen, Zeilenumbruch, ss statt ß) und in Teilen (Straße ohne
 * Ort, eine Zeile des Kleingedruckten). Alles steckt in einem Muster und läuft in einem Durchgang über den Text.
 *
 * <p>Nicht erkannt wird, was über mehrere Elemente verteilt ist, sowie freier Text, der nirgends im Formular steht.</p>
 */
final class SignaturKiMuster {

    private static final String LEER = "[\\s\\u00A0\\u2000-\\u200B\\u202F\\u205F\\u3000]";
    /** Zwischen zwei Ziffern einer Nummer: Leerraum, Klammern, Schräg-, Binde- und Gedankenstriche oder ein Mittelpunkt. */
    private static final String IN_NUMMER = "(?:\\u00B7|[\\s\\u00A0\\u2000-\\u200B\\u202F()/.\\u2010-\\u2015\\u2212-]{0,4}+)";
    private static final String KEIN_WORT_DAVOR = "(?<![\\p{L}\\p{N}])";
    private static final String KEIN_WORT_DANACH = "(?![\\p{L}\\p{N}])";

    private static final String PLATZHALTER = "\\{\\{[^{}]{0,60}+}}";
    // Der Blick zurück ist nötig: Ohne ihn fängt die Suche in einem langen Wort an jedem Zeichen neu an.
    private static final String MAILADRESSE = "(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]++@[\\p{L}\\p{N}-]++(?:\\.[\\p{L}\\p{N}-]++)++";
    private static final String IBAN = KEIN_WORT_DAVOR + "[A-Z]{2}\\d{2}(?:" + LEER + "?+[0-9A-Z]{4}){3,7}+(?:" + LEER + "?+[0-9A-Z]{1,3})?+"
            + KEIN_WORT_DANACH;
    private static final String HANDELSREGISTER = KEIN_WORT_DAVOR + "HR[AB]" + LEER + "*+\\d++";
    /** Mit + oder 0 am Anfang ab sechs Ziffern, sonst ab sieben – Jahre, Uhrzeiten und Postleitzahlen bleiben Text. */
    private static final String NUMMER = "(?<![\\d#])(?:(?:\\+" + LEER + "?+|0)\\d(?:" + IN_NUMMER + "\\d){4,}+|\\d(?:" + IN_NUMMER + "\\d){6,}+)";

    private static final Pattern LEERRAUM = Pattern.compile(LEER + "++");
    private static final Pattern TEILE = Pattern.compile("[,;|\\u00B7\\u2022\\r\\n]");
    private static final Pattern POSTLEITZAHL = Pattern.compile("^\\d{4,5}\\s++");
    private static final Pattern RECHTSFORM = Pattern.compile("(?i)\\s(?:GmbH|mbH|UG|AG|KG|OHG|GbR|e\\.)(?:\\s.*+)?$");
    private static final Pattern VIER_ZIFFERN = Pattern.compile("(?:\\D*+\\d){4}");
    private static final int MIN_GANZ = 3;
    /** Kürzere Bruchstücke stünden auch in normalem Text. */
    private static final int MIN_TEIL = 5;

    private SignaturKiMuster() {
    }

    static Pattern fuer(SignaturDaten daten) {
        String bekannte = bekannte(daten).stream().sorted(Comparator.comparingInt(String::length).reversed())
                .map(SignaturKiMuster::tolerant).distinct().collect(Collectors.joining("|"));
        List<String> muster = new ArrayList<>(List.of(PLATZHALTER, MAILADRESSE, IBAN, HANDELSREGISTER, NUMMER));
        if (!bekannte.isEmpty()) {
            muster.add(KEIN_WORT_DAVOR + "(?:" + bekannte + ")" + KEIN_WORT_DANACH);
        }
        return Pattern.compile(String.join("|", muster), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static Set<String> bekannte(SignaturDaten d) {
        Set<String> werte = new LinkedHashSet<>();
        String website = SignaturSicherheit.websiteAnzeige(d.website());
        SignaturDaten.Social social = d.social();
        nimm(werte, MIN_GANZ, Stream.of(d.name(), d.position(), d.abteilung(), d.firma(), RECHTSFORM.matcher(d.firma().strip()).replaceFirst(""),
                d.telefon(), d.mobil(), d.fax(), d.email(), d.website(), website, website.startsWith("www.") ? website.substring(4) : "",
                d.adresse(), d.slogan(), social.facebook(), social.instagram(), social.linkedin(), social.whatsapp()));
        for (String text : List.of(d.adresse(), d.zusatz())) {
            nimm(werte, MIN_TEIL, text.lines());
            for (String teil : TEILE.split(text)) {
                String sauber = teil.strip();
                // „Geschäftsführer: Max Mustermann“ – der Name allein, die Bezeichnung nicht.
                nimm(werte, MIN_TEIL, Stream.of(sauber, sauber.substring(sauber.indexOf(':') + 1),
                        POSTLEITZAHL.matcher(sauber).replaceFirst("")));
                nimm(werte, MIN_TEIL, LEERRAUM.splitAsStream(sauber).filter(wort -> VIER_ZIFFERN.matcher(wort).lookingAt()));
            }
        }
        return werte;
    }

    private static void nimm(Collection<String> ziel, int mindestens, Stream<String> werte) {
        werte.map(String::strip).filter(w -> w.length() >= mindestens).forEach(ziel::add);
    }

    /** Dieselben Wörter, gleich wie sie getrennt sind; ss und ß sowie alle Bindestriche gelten als gleich. */
    private static String tolerant(String wert) {
        return LEERRAUM.splitAsStream(wert).filter(w -> !w.isEmpty()).map(SignaturKiMuster::wort).collect(Collectors.joining(LEER + "*+"));
    }

    private static String wort(String wort) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < wort.length(); i++) {
            char c = wort.charAt(i);
            boolean doppelS = wort.regionMatches(true, i, "ss", 0, 2);
            if (doppelS || c == 'ß' || c == 'ẞ') {
                // Atomar: ß und ẞ sind ohne Groß/Klein dasselbe Zeichen, sonst verdoppelte jedes ß die Suchwege.
                sb.append("(?>ss|ß|ẞ)");
                i += doppelS ? 1 : 0;
            } else if (c == '-' || c >= '\u2010' && c <= '\u2015') {
                sb.append("[\\u2010-\\u2015-]");
            } else if (Character.isLetterOrDigit(c) || Character.isSurrogate(c)) {
                sb.append(c);
            } else {
                sb.append('\\').append(c);
            }
        }
        return sb.toString();
    }
}
