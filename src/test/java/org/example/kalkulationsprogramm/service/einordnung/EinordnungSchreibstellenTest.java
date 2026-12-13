package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Architektur-Schutz „ein Besitzer“: Ablage und Papierkorb einer Mail ändert nur der
 * Einordnungs-Kern. Der Build wird rot, wenn
 * <ul>
 *   <li>außerhalb von {@code service/einordnung} jemand {@code setDeletedAt(…)} aufruft, oder</li>
 *   <li>eine Abfrage (JPQL oder nativ, auch per JdbcTemplate) per {@code UPDATE … SET} die
 *       Einordnungs-Spalten oder {@code deleted_at} setzt.</li>
 * </ul>
 * Die Einordnung selbst hat nur paketinterne Mutatoren – das prüft schon der Compiler.
 */
class EinordnungSchreibstellenTest {

    private static final Path QUELLEN = Path.of("src", "main", "java");
    private static final Path KERN = QUELLEN.resolve(
            Path.of("org", "example", "kalkulationsprogramm", "service", "einordnung"));

    /** Aufruf von setDeletedAt, auch mit Leerzeichen oder Zeilenumbruch vor der Klammer. */
    private static final Pattern PAPIERKORB_SETZEN = Pattern.compile("\\bsetDeletedAt\\s*+\\(");

    /** SET-Teil eines UPDATE bis zum WHERE (oder Ende der Anweisung). */
    private static final Pattern UPDATE_SET = Pattern.compile(
            "(?i)\\bUPDATE\\s++\\w++(?:\\s++(?!SET\\b)\\w++)?\\s++SET\\b((?:(?!\\bWHERE\\b)[^;])*+)");

    /** Einordnungs-Spalten und Papierkorb, als Spalte oder JPA-Pfad. */
    private static final Pattern GESCHUETZTE_SPALTE = Pattern.compile(
            "(?i)\\b(?:\\w++\\.)?+(?:einordnung\\w*+|eingeordnet\\w*+|deleted_?at)\\b");

    static boolean setztPapierkorb(String code) {
        return PAPIERKORB_SETZEN.matcher(code).find();
    }

    static boolean setztEinordnungPerAbfrage(String code) {
        Matcher update = UPDATE_SET.matcher(code);
        while (update.find()) {
            if (GESCHUETZTE_SPALTE.matcher(update.group(1)).find()) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("Schutzmuster erkennen Umgehungen und lassen Erlaubtes durch")
    void schutzmusterErkennenUmgehungen() {
        List.of("email.setDeletedAt(LocalDateTime.now())", "mail.setDeletedAt (null)", "e\n    .setDeletedAt(\nnull)")
                .forEach(code -> assertThat(setztPapierkorb(code)).as(code).isTrue());
        assertThat(setztPapierkorb("email.getDeletedAt()")).isFalse();

        List.of("UPDATE Email e SET e.deletedAt = :jetzt WHERE e.id = :id",
                "\"UPDATE email SET deleted_at = now() \" + \"WHERE id = :id\"",
                "update email set einordnung_kategorie = 'SPAM' where id = :id",
                "UPDATE Email e SET e.einordnung.kategorie = 'SPAM'",
                "UPDATE email SET subject = 'x', eingeordnet_am = now() WHERE id = 1")
                .forEach(code -> assertThat(setztEinordnungPerAbfrage(code)).as(code).isTrue());
        List.of("UPDATE Email e SET e.parentEmail = null WHERE e.deletedAt IS NULL",
                "UPDATE email SET is_read = true WHERE einordnung_kategorie = 'SPAM'",
                "SELECT e FROM Email e WHERE e.deletedAt IS NULL")
                .forEach(code -> assertThat(setztEinordnungPerAbfrage(code)).as(code).isFalse());
    }

    @Test
    @DisplayName("Papierkorb und Einordnung setzt nur der Einordnungs-Kern")
    void nurDerKernSchreibt() throws IOException {
        List<Path> javaDateien;
        try (Stream<Path> dateien = Files.walk(QUELLEN)) {
            javaDateien = dateien.filter(datei -> datei.toString().endsWith(".java")).toList();
        }
        assertThat(javaDateien).as("Kern nicht gefunden – sucht der Test im falschen Ordner?")
                .anyMatch(datei -> datei.startsWith(KERN));

        List<String> papierkorb = javaDateien.stream()
                .filter(datei -> !datei.startsWith(KERN))
                .filter(datei -> setztPapierkorb(lies(datei)))
                .map(Path::toString).sorted().toList();
        assertThat(papierkorb).as("setDeletedAt nur über EinordnungService.loesche/stelleWiederHer").isEmpty();

        List<String> abfragen = javaDateien.stream()
                .filter(datei -> setztEinordnungPerAbfrage(lies(datei)))
                .map(Path::toString).sorted().toList();
        assertThat(abfragen).as("Abfragen setzen Einordnung oder Papierkorb nie direkt – nur der Kern").isEmpty();
    }

    private static String lies(Path datei) {
        try {
            return Files.readString(datei);
        } catch (IOException e) {
            throw new IllegalStateException("Quelldatei nicht lesbar: " + datei, e);
        }
    }
}
