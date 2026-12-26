package org.example.kalkulationsprogramm.service.abwesenheit;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code scripts/demo/demo-abwesenheit.sql} zeigt die Texte, die das Programm selbst vorschlägt, und wird auch geladen. */
class DemoAbwesenheitTest {

    @Test
    @DisplayName("Demo: Texte sind die Vorschläge des Programms, die Datei gehört zum Laden")
    void textePassen() throws IOException {
        String sql = Files.readString(Path.of("scripts/demo/demo-abwesenheit.sql"));

        assertThat(sql).contains("$persoenlich$" + AbwesenheitText.VORSCHLAG_PERSOENLICH.nachricht() + "$persoenlich$",
                "$betrieb$" + AbwesenheitText.VORSCHLAG_BETRIEB.nachricht() + "$betrieb$",
                "'" + AbwesenheitText.STANDARD_BETREFF + "'");
        assertThat(Files.readString(Path.of("scripts/demo/einrichten.sh"))).contains("demo-signaturen.sql demo-abwesenheit.sql");
    }
}
