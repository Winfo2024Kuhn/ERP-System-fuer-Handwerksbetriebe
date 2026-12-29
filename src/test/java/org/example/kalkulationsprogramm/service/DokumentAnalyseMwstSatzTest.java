package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.nio.file.Path;

import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

/**
 * An der Lieferantenrechnung steht der MwSt-Satz als Anteil (0,19; Spalte {@code numeric(5,4)}). Der Prompt verlangt
 * das auch so, liefert die KI trotzdem Prozent (19), würde das Speichern sonst am Wertebereich scheitern (Issue #577).
 */
class DokumentAnalyseMwstSatzTest {

    @TempDir
    Path ablage;

    private DokumentAnalyseService service;

    @BeforeEach
    void setUp() {
        JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
        service = new DokumentAnalyseService(mapper, mock(LieferantDokumentRepository.class),
                mock(ZugferdExtractorService.class), mock(LieferantGeschaeftsdokumentRepository.class),
                mock(KiDienst.class), mock(ApplicationEventPublisher.class), new LieferantDokumentAbgleich(mapper,
                        mock(GespeichertePositionen.class)),
                mock(LieferantDokumentVerknuepfungSperreRepository.class),
                mock(LieferantDokumentPositionService.class), new LieferantDokumentPositionLeser(mapper),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                new LieferantDokumentDateiService(ablage.toString(), ablage.toString(),
                        ablage.resolve("attachments").toString(),
                        ablage.resolve("attachments").resolve("lieferanten").toString(),
                        mock(EmailAttachmentRepository.class)),
                mock(BankverbindungAbgleich.class));
    }

    @ParameterizedTest(name = "KI liefert {0}")
    @CsvSource({ "19, 0.19", "0.19, 0.19" })
    @DisplayName("Vorschau beim Hochladen: MwSt-Satz kommt als Anteil an")
    void vorschauTraegtAnteil(String kiSatz, BigDecimal erwartet) {
        LieferantDokumentDto.AnalyzeResponse antwort = ReflectionTestUtils.invokeMethod(
                service, "parseJsonToAnalyzeResponse", kiAntwort(kiSatz));

        assertThat(antwort.getMwstSatz()).isEqualByComparingTo(erwartet);
    }

    @ParameterizedTest(name = "KI liefert {0}")
    @CsvSource({ "19, 0.19", "0.19, 0.19" })
    @DisplayName("Gespeicherte Rechnung: MwSt-Satz kommt als Anteil an")
    void geschaeftsdokumentTraegtAnteil(String kiSatz, BigDecimal erwartet) {
        LieferantGeschaeftsdokument dokument = ReflectionTestUtils.invokeMethod(
                service, "mapJsonToData", kiAntwort(kiSatz));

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
