package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import tools.jackson.databind.json.JsonMapper;

/**
 * An der Lieferantenrechnung steht der MwSt-Satz als Anteil (0,19; Spalte {@code numeric(5,4)}). Der Prompt verlangt
 * das auch so, liefert die KI trotzdem Prozent (19), würde das Speichern sonst am Wertebereich scheitern (Issue #577).
 */
class DokumentAnalyseMwstSatzTest {

    private final JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();

    @ParameterizedTest(name = "KI liefert {0}")
    @CsvSource({ "19, 0.19", "0.19, 0.19" })
    @DisplayName("Vorschau beim Hochladen: MwSt-Satz kommt als Anteil an")
    void vorschauTraegtAnteil(String kiSatz, BigDecimal erwartet) {
        LieferantDokumentDto.AnalyzeResponse antwort = new KiVorschauLeser(mapper)
                .parseJsonToAnalyzeResponse(kiAntwort(kiSatz));

        assertThat(antwort.getMwstSatz()).isEqualByComparingTo(erwartet);
    }

    @ParameterizedTest(name = "KI liefert {0}")
    @CsvSource({ "19, 0.19", "0.19, 0.19" })
    @DisplayName("Gespeicherte Rechnung: MwSt-Satz kommt als Anteil an")
    void geschaeftsdokumentTraegtAnteil(String kiSatz, BigDecimal erwartet) {
        LieferantGeschaeftsdokument dokument = new KiAntwortLeser(mapper).mapJsonToData(kiAntwort(kiSatz));

        assertThat(dokument.getMwstSatz()).isEqualByComparingTo(erwartet);
    }

    private static String kiAntwort(String mwstSatz) {
        return """
                {
                  "istGeschaeftsdokument": true,
                  "dokumentTyp": "RECHNUNG",
                  "dokumentNummer": "RE-2026-0815",
                  "dokumentDatum": "2026-11-03",
                  "betragNetto": 100.00,
                  "betragBrutto": 119.00,
                  "mwstSatz": %s
                }
                """.formatted(mwstSatz);
    }
}
