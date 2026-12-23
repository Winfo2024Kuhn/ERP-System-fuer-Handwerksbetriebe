package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Platzhalter, die das Formularwesen für Briefvorlagen anbietet. */
class FormularTemplateServicePlatzhalterTest {

    @TempDir
    private Path dir;

    @Test
    @DisplayName("Leistungsdatum wird direkt hinter dem Datum angeboten")
    void leistungsdatum() {
        FormularTemplateService service =
                new FormularTemplateService(dir.toString(), "vorlage.html", null, null, null, null);
        assertThat(service.getSupportedPlaceholders()).containsSequence("{{DATUM}}", "{{LEISTUNGSDATUM}}");
    }
}
