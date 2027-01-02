package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Wächter: Jeder Eintragstyp, den eine Quelle der Glocke liefert, steht in {@link MeldungsEinordnung}. Sonst wäre eine
 * neue Aufgabe still eine Neuigkeit und fehlte in der roten Zahl.
 *
 * <p>Gelesen wird der Quelltext: das zweite Argument (type) jedes {@code new BenachrichtigungEintragDto(…)}.
 */
class GlockenTypenEingeordnetTest {

    private static final Path PAKET = Path.of("src", "main", "java", "org", "example", "kalkulationsprogramm", "service",
            "benachrichtigung");
    private static final String AUFRUF = "new BenachrichtigungEintragDto(";

    /** Wo der Typ erst zur Laufzeit feststeht: was dort ankommt. Neue Stellen hier mit ihren Typen eintragen. */
    private static final Map<String, List<String>> ZUR_LAUFZEIT = Map.of(
            "BenachrichtigungService typ", List.of("SICHERUNG", "UPDATE"),
            "BenachrichtigungService t.typ()", List.of("SPRACHNACHRICHT", "VERPASSTER_ANRUF"),
            "MailBenachrichtigungen art", List.of(BenachrichtigungService.EMAIL_ART),
            "LangeKrankheitBenachrichtigungen art", List.of(LangeKrankheitBenachrichtigungen.LOHNFORTZAHLUNG_ENDET,
                    LangeKrankheitBenachrichtigungen.UMSTELLEN, LangeKrankheitBenachrichtigungen.URLAUB,
                    LangeKrankheitBenachrichtigungen.GESPRAECH));

    @Test
    @DisplayName("Jeder Eintragstyp der Glocke ist eingeordnet")
    void jederTypIstEingeordnet() throws IOException {
        List<String> typen = new ArrayList<>();
        try (Stream<Path> dateien = Files.list(PAKET)) {
            for (Path datei : dateien.filter(d -> d.toString().endsWith("Benachrichtigungen.java")
                    || d.endsWith("BenachrichtigungService.java")).sorted().toList()) {
                typen.addAll(typen(datei));
            }
        }
        assertThat(typen).contains("TERMIN", "BAUTAGEBUCH", "EINGANG_FAELLIG", "ORGANIGRAMM", "EMAIL");
        assertThat(typen).allSatisfy(typ -> assertThat(MeldungsEinordnung.kennt(typ))
                .as("Typ %s fehlt in MeldungsEinordnung", typ).isTrue());
    }

    private static List<String> typen(Path datei) throws IOException {
        String quelltext = Files.readString(datei);
        String klasse = datei.getFileName().toString().replace(".java", "");
        List<String> typen = new ArrayList<>();
        for (int i = quelltext.indexOf(AUFRUF); i >= 0; i = quelltext.indexOf(AUFRUF, i + 1)) {
            String ausdruck = zweitesArgument(quelltext, i + AUFRUF.length());
            Matcher konstante = Pattern.compile("static final String " + Pattern.quote(ausdruck) + " = \"([A-Z_]++)\"")
                    .matcher(quelltext);
            if (ausdruck.startsWith("\"")) {
                typen.add(ausdruck.substring(1, ausdruck.length() - 1));
            } else if (konstante.find()) {
                typen.add(konstante.group(1));
            } else {
                assertThat(ZUR_LAUFZEIT).as("Welche Typen liefert diese Stelle?").containsKey(klasse + " " + ausdruck);
                typen.addAll(ZUR_LAUFZEIT.get(klasse + " " + ausdruck));
            }
        }
        return typen;
    }

    /** Text zwischen dem ersten und zweiten Komma auf oberster Ebene; Klammern und Texte werden übersprungen. */
    private static String zweitesArgument(String quelltext, int ab) {
        int tiefe = 0;
        boolean inText = false;
        int start = -1;
        for (int i = ab; i < quelltext.length(); i++) {
            char c = quelltext.charAt(i);
            if (c == '"' && quelltext.charAt(i - 1) != '\\') {
                inText = !inText;
            } else if (!inText && c == '(') {
                tiefe++;
            } else if (!inText && c == ')') {
                tiefe--;
            } else if (!inText && c == ',' && tiefe == 0) {
                if (start >= 0) {
                    return quelltext.substring(start, i).strip();
                }
                start = i + 1;
            }
        }
        throw new AssertionError("Aufruf ohne zweites Argument");
    }
}
