package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.MultiInvoiceAnalyzeResponse;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterFehler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Hochladen einer PDF mit mehreren Rechnungen: Seiten teilen und auf die Einzelanalyse zurückfallen. */
class MehrereRechnungenVorschauTest {

    private static final String EINZELN = "{\"dokumentTyp\":\"RECHNUNG\",\"dokumentNummer\":\"EINZEL-1\"}";

    @TempDir
    Path ablage;

    private DokumentAnalyseTestAufbau analyse;

    @BeforeEach
    void setUp() {
        analyse = new DokumentAnalyseTestAufbau(ablage);
    }

    /** Die Seiten der Teil-PDF; der Testaufbau macht Seite n genau 100 + n Punkte breit. */
    private static List<Integer> seiten(MultiInvoiceAnalyzeResponse ergebnis) throws IOException {
        try (PDDocument pdf = Loader.loadPDF(Base64.getDecoder().decode(ergebnis.getSplitPdfBase64()))) {
            List<Integer> seiten = new ArrayList<>();
            for (PDPage seite : pdf.getPages()) {
                seiten.add(Math.round(seite.getMediaBox().getWidth()) - 100);
            }
            return seiten;
        }
    }

    @Nested
    @DisplayName("Seitenangaben der KI")
    class Seitenangaben {

        @ParameterizedTest(name = "„{0}“ von 4 Seiten → {1}")
        @CsvSource(delimiter = '|', value = {
                "1-2       | 1,2",
                "1,3       | 1,3",
                "1-2, 4    | 1,2,4",
                "' 2 - 3 ' | 2,3",
                "3,1       | 3,1",
                "alle      | 1,2,3,4",
                "ALLE      | 1,2,3,4",
                "3-9       | 3,4",
                "0-1       | 1",
                "2,9       | 2",
                "9         | ''",
                "3-2       | ''",
                "Seite 1   | 1,2,3,4",
                "2-        | 1,2,3,4",
                "''        | 1,2,3,4" })
        @DisplayName("Seitenbereich wird gelesen, Unlesbares heißt alle Seiten")
        void seitenbereich(String angabe, String erwartet) throws Exception {
            analyse.kiAntwortet("[{\"seiten\":\"%s\",\"dokumentNummer\":\"A-1\"}]".formatted(angabe));

            var ergebnisse = analyse.vorschauMehrere(analyse.pdf("rechnungen.pdf", 4), "rechnungen.pdf");

            List<Integer> seiten = erwartet.isEmpty() ? List.of()
                    : java.util.Arrays.stream(erwartet.split(",")).map(Integer::valueOf).toList();
            assertThat(ergebnisse).hasSize(1);
            assertThat(seiten(ergebnisse.getFirst())).isEqualTo(seiten);
            assertThat(ergebnisse.getFirst().getPageRange()).as("unverändert, wie die KI sie nennt").isEqualTo(angabe);
        }

        @Test
        @DisplayName("Fehlt die Angabe, gelten alle Seiten")
        void ohneAngabe() throws Exception {
            analyse.kiAntwortet("[{\"dokumentNummer\":\"A-1\"}]");

            var ergebnisse = analyse.vorschauMehrere(analyse.pdf("rechnungen.pdf", 2), "rechnungen.pdf");

            assertThat(ergebnisse.getFirst().getPageRange()).isEqualTo("alle");
            assertThat(seiten(ergebnisse.getFirst())).containsExactly(1, 2);
        }
    }

    @Test
    @DisplayName("Zwei Rechnungen: jede mit eigenen Daten und eigener Teil-PDF, nur ein KI-Aufruf")
    void zweiRechnungen() throws Exception {
        analyse.kiAntwortet("""
                [{"seiten":"1-2","dokumentTyp":"RECHNUNG","dokumentNummer":"A-1","betragBrutto":119},
                 {"seiten":"3","dokumentTyp":"GUTSCHRIFT","dokumentNummer":"B-1","betragBrutto":"1.234,56"}]""");

        var ergebnisse = analyse.vorschauMehrere(analyse.pdf("rechnungen.pdf", 3), "Rechnungen.PDF");

        assertThat(ergebnisse).hasSize(2);
        assertThat(ergebnisse.get(0).getAnalyzeResponse().getDokumentNummer()).isEqualTo("A-1");
        assertThat(seiten(ergebnisse.get(0))).containsExactly(1, 2);
        assertThat(ergebnisse.get(1).getAnalyzeResponse())
                .as("nicht lesbare Angaben: der Eintrag bleibt, nur ohne Daten").isNull();
        assertThat(seiten(ergebnisse.get(1))).containsExactly(3);
        assertThat(analyse.kiAufrufe).singleElement().satisfies(aufruf -> {
            assertThat(aufruf.text()).startsWith("Analysiere dieses PDF-Dokument SEHR SORGFÄLTIG.")
                    .endsWith("- SEPA-Lastschrift ist NICHT Vorauskasse\n");
            assertThat(aufruf.anfrage().systemAnweisung()).isEmpty();
        });
        // Bei mehreren Rechnungen ist unklar, zu welcher die eingebettete XML gehört.
        verify(analyse.zugferd, org.mockito.Mockito.never()).extract(any(), any());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(quoteCharacter = '~', delimiter = '|', value = {
            "leeres Array     | []",
            "Objekt statt Array | {\"dokumentNummer\":\"A-1\"}",
            "kein JSON        | Das sind zwei Rechnungen." })
    @DisplayName("Keine brauchbare Aufteilung: Einzelanalyse der ganzen PDF, Original als Teil-PDF")
    void rueckfallAufEinzelanalyse(String fall, String kiText) throws Exception {
        Path pdf = analyse.pdf("rechnungen.pdf", 2);
        analyse.kiAntwortet(kiText, EINZELN);

        pruefeRueckfall(analyse.vorschauMehrere(pdf, "rechnungen.pdf"), pdf);
        assertThat(analyse.kiAufrufe).hasSize(2);
    }

    @Test
    @DisplayName("KI-Aufruf gescheitert: Einzelanalyse der ganzen PDF, Original als Teil-PDF")
    void rueckfallNachKiFehler() throws Exception {
        Path pdf = analyse.pdf("rechnungen.pdf", 2);
        analyse.kiAntwortet(new KiAnbieterFehler("Anfrage abgelehnt.", 400, false), EINZELN);

        pruefeRueckfall(analyse.vorschauMehrere(pdf, "rechnungen.pdf"), pdf);
    }

    @Test
    @DisplayName("PDF lässt sich nicht öffnen: Einzelanalyse, Original als Teil-PDF")
    void rueckfallBeiKaputterPdf() throws Exception {
        Path pdf = analyse.datei("kaputt.pdf", "Das ist keine PDF.".getBytes(StandardCharsets.UTF_8));
        analyse.kiAntwortet("[{\"seiten\":\"1\",\"dokumentNummer\":\"A-1\"}]", EINZELN);

        pruefeRueckfall(analyse.vorschauMehrere(pdf, "kaputt.pdf"), pdf);
    }

    private static void pruefeRueckfall(List<MultiInvoiceAnalyzeResponse> ergebnisse, Path pdf) throws IOException {
        assertThat(ergebnisse).hasSize(1);
        assertThat(ergebnisse.getFirst().getPageRange()).isEqualTo("alle");
        assertThat(ergebnisse.getFirst().getAnalyzeResponse().getDokumentNummer()).isEqualTo("EINZEL-1");
        assertThat(Base64.getDecoder().decode(ergebnisse.getFirst().getSplitPdfBase64()))
                .isEqualTo(Files.readAllBytes(pdf));
    }

    @Test
    @DisplayName("Auch die Einzelanalyse ergibt nichts: leere Liste")
    void nichtsLesbar() throws Exception {
        analyse.ohneKi();

        assertThat(analyse.vorschauMehrere(analyse.pdf("rechnungen.pdf", 2), "rechnungen.pdf")).isEmpty();
    }

    @Nested
    @DisplayName("Keine PDF")
    class KeinePdf {

        @Test
        @DisplayName("Foto: gleich die Einzelanalyse, ohne Teil-PDF")
        void foto() throws Exception {
            analyse.kiAntwortet(EINZELN);

            var ergebnisse = analyse.vorschauMehrere(analyse.datei("foto.jpg", new byte[] { 1 }), "foto.jpg");

            assertThat(ergebnisse).hasSize(1);
            assertThat(ergebnisse.getFirst().getPageRange()).isEqualTo("alle");
            assertThat(ergebnisse.getFirst().getAnalyzeResponse().getDokumentNummer()).isEqualTo("EINZEL-1");
            assertThat(ergebnisse.getFirst().getSplitPdfBase64()).isNull();
            assertThat(analyse.kiAufrufe).singleElement()
                    .satisfies(aufruf -> assertThat(aufruf.text()).isEqualTo("Analysiere dieses Dokument."));
        }

        @Test
        @DisplayName("Foto nicht lesbar: leere Liste")
        void fotoNichtLesbar() throws Exception {
            analyse.ohneKi();

            assertThat(analyse.vorschauMehrere(analyse.datei("foto.jpg", new byte[] { 1 }), "foto.jpg")).isEmpty();
        }
    }
}
