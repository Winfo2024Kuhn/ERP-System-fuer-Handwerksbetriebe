package org.example.kalkulationsprogramm.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

/** Ordner finden und Namen pruefen. Die Migrationen selbst: DatenbankKompatibilitaetErweiterungenTest. */
class ErweiterungMigrationenTest {

    private static final String TESTORT = "db/erweiterungen-test/";

    @TempDir
    Path ordner;

    @Test
    @DisplayName("Ordner fehlt: keine Erweiterung, die Datenbank wird nicht angefasst")
    void ohneErweiterung() {
        DataSource dataSource = Mockito.mock(DataSource.class);
        ErweiterungMigrationen migrationen = new ErweiterungMigrationen(TESTORT + "gibt-es-nicht");

        migrationen.migriere(dataSource);

        assertThat(migrationen.namen()).isEmpty();
        Mockito.verifyNoInteractions(dataSource);
    }

    @Test
    @DisplayName("Mehrere Erweiterungen: jede einmal, alphabetisch")
    void alphabetisch() {
        assertThat(new ErweiterungMigrationen(TESTORT + "zwei").namen()).containsExactly("testerweiterung", "testerweiterung2");
    }

    @Test
    @DisplayName("Ungueltiger Ordnername: Abbruch mit Name, auch die gueltige Erweiterung laeuft nicht an")
    void ungueltigerOrdnername() {
        DataSource dataSource = Mockito.mock(DataSource.class);

        assertThatThrownBy(() -> new ErweiterungMigrationen(TESTORT + "ungueltig").migriere(dataSource))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"Falscher_Name\"");
        Mockito.verifyNoInteractions(dataSource);
    }

    @ParameterizedTest
    @ValueSource(strings = { "a", "a1", "abcdefghijklmnopqrstuvwxyz1234" })
    @DisplayName("Erlaubt: Kleinbuchstabe am Anfang, danach Kleinbuchstaben und Ziffern, hoechstens 30 Zeichen")
    void erlaubteNamen(String name) throws IOException {
        assertThat(namenAusJar("db/erweiterungen/" + name + "/V1__x.sql")).containsExactly(name);
    }

    @ParameterizedTest
    @ValueSource(strings = { "1a", "A", "a-b", "a_b", "a b", "ä", "abcdefghijklmnopqrstuvwxyz12345", "V1__ohne_ordner.sql" })
    @DisplayName("Alles andere ist kein gueltiger Name und steht lesbar in der Meldung")
    void verboteneNamen(String name) {
        String pfad = name.endsWith(".sql") ? name : name + "/V1__x.sql";
        assertThatThrownBy(() -> namenAusJar("db/erweiterungen/" + pfad))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"" + name + "\"");
    }

    @ParameterizedTest
    @ValueSource(strings = { "V1__plan.sql", "V12__plan_und_mehr.sql", "unterordner/V2__plan.sql" })
    @DisplayName("Erlaubte Dateinamen: V, Nummer ab 1, zwei Unterstriche")
    void erlaubteDateien(String datei) throws IOException {
        assertThat(namenAusJar("db/erweiterungen/beispiel/" + datei)).containsExactly("beispiel");
    }

    @ParameterizedTest
    @ValueSource(strings = { "R__sicht.sql", "beforeMigrate.sql", "afterMigrate__rechte.sql", "V0__start.sql",
            "V1_ein_unterstrich.sql", "v1__klein.sql", "V1.1__punkt.sql", "U1__zurueck.sql", "B1__basis.sql" })
    @DisplayName("Wiederholbare Migrationen, Callbacks, V0 und Tippfehler: Abbruch statt still laufen oder fehlen")
    void verboteneDateien(String datei) {
        assertThatThrownBy(() -> namenAusJar("db/erweiterungen/beispiel/" + datei))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("\"beispiel\"")
                .hasMessageContaining("\"" + datei + "\"");
    }

    /** Im Betrieb liegen die Dateien im gepackten JAR, nicht im Dateisystem. */
    private List<String> namenAusJar(String datei) throws IOException {
        Path jar = ordner.resolve("erweiterung.jar");
        try (JarOutputStream aus = new JarOutputStream(Files.newOutputStream(jar))) {
            aus.putNextEntry(new JarEntry("db/"));
            aus.putNextEntry(new JarEntry("db/erweiterungen/"));
            aus.putNextEntry(new JarEntry(datei));
            aus.write("SELECT 1;".getBytes());
            aus.closeEntry();
        }
        try (URLClassLoader lader = new URLClassLoader(new URL[] { jar.toUri().toURL() }, null)) {
            return new ErweiterungMigrationen("db/erweiterungen", lader).namen();
        }
    }
}
