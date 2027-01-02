package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.FormBlockRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.DocBlockRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.GeneratePdfRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.KopfdatenRequest;
import org.example.kalkulationsprogramm.controller.advice.RestExceptionHandler;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.FirmeninformationDto;
import org.example.kalkulationsprogramm.mapper.ZugferdRechnungMapper;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.FirmeninformationService;
import org.example.kalkulationsprogramm.service.RechnungPdfService;
import org.example.kalkulationsprogramm.service.ZugferdErstellService;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.service.zugferd.ZugferdKaeuferErmittlung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.mustangproject.validator.ZUGFeRDValidator;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import tools.jackson.databind.json.JsonMapper;

/**
 * Skonto Ende zu Ende: Anfrage aus dem Editor → Satz im PDF und Zeile in der E-Rechnung, auf den Cent gleich
 * und mit dem eigenen Leser wieder lesbar. Nur Dummy-Daten (Max Mustermann).
 */
class DokumentGeneratorControllerSkontoTest {

    @TempDir
    private Path dir;

    private static DokumentGeneratorController controller() {
        FirmeninformationDto dto = new FirmeninformationDto();
        dto.setFirmenname("Musterbetrieb GmbH");
        dto.setStrasse("Musterstraße 1");
        dto.setPlz("12345");
        dto.setOrt("Musterstadt");
        dto.setEmail("info@musterbetrieb.example");
        dto.setUstIdNr("DE123456789");
        dto.setIban("DE89 3704 0044 0532 0130 00");
        FirmeninformationService firma = mock(FirmeninformationService.class);
        when(firma.getFirmeninformation()).thenReturn(dto);
        AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
        SteuerartErmittlung ermittlung = TestSteuer.ermittlung(Steuerart.REGEL, dokumente);
        return new DokumentGeneratorController(new RechnungPdfService(),
                new ZugferdErstellService(firma, new ZugferdKaeuferErmittlung(dokumente)),
                new ZugferdRechnungMapper(), ermittlung);
    }

    private static GeneratePdfRequest anfrage(BigDecimal prozent, Integer tage) {
        return anfrage("RECHNUNG", prozent, tage, null, List.of());
    }

    private static GeneratePdfRequest anfrage(String typ, BigDecimal prozent, Integer tage, Boolean skontoImText,
            List<FormBlockRequest> vorlage) {
        return new GeneratePdfRequest(typ, "Standard",
                new KopfdatenRequest("RE-2027-0042", "2027-01-02", "2026-12-20", null, "Max Mustermann",
                        "Musterweg 7\n54321 Beispielstadt", "Badsanierung", "K-1001", null, null, null, null, null, 14,
                        prozent, tage, skontoImText),
                vorlage,
                List.of(new DocBlockRequest("1", "SERVICE", null, "1", "Geländer", 1.0, "psch", 1000.0, null, false,
                        null, null, null, null, null)),
                null, null, null, null, null, null, null, Steuerart.REGEL, null);
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc).replaceAll("\\s++", " ");
        }
    }

    private String xml(byte[] pdf) throws Exception {
        Path datei = dir.resolve("export.pdf");
        Files.write(datei, pdf);
        assertThat(new ZUGFeRDValidator().validate(datei.toString())).doesNotContain("<error")
                .contains("<summary status=\"valid\"/>");
        return new ZUGFeRDImporter(datei.toString()).getUTF8();
    }

    @Test
    @DisplayName("1.190 € mit 2 % in 10 Tagen: PDF und E-Rechnung nennen dasselbe Skonto")
    void mitSkonto() throws Exception {
        byte[] pdf = controller().generateZugferdPdf(anfrage(new BigDecimal("2"), 10)).getBody();

        assertThat(text(pdf)).contains("Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €");
        assertThat(xml(pdf)).contains("#SKONTO#TAGE=10#PROZENT=2.00#").contains("1190.00");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Angebot", "NACHTRAGSANGEBOT", "Auftragsbestätigung" })
    @DisplayName("Angebot und Auftragsbestätigung nennen Prozent und Tage ohne Textbaustein")
    void angebotDrucktDenSatzVonSelbst(String typ) throws Exception {
        assertThat(text(controller().generatePdf(anfrage(typ, new BigDecimal("2"), 10, null, List.of())).getBody()))
                .contains("2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum")
                .doesNotContain("23,80");
        assertThat(text(controller().generatePdf(anfrage(typ, null, null, null, List.of())).getBody()))
                .doesNotContain("Skonto");
    }

    @Test
    @DisplayName("Steht das Skonto schon im Text, druckt das PDF keinen zweiten Satz; die E-Rechnung behält es")
    void skontoImText() throws Exception {
        byte[] pdf = controller().generateZugferdPdf(anfrage("RECHNUNG", new BigDecimal("2"), 10, true, List.of()))
                .getBody();

        assertThat(text(pdf)).doesNotContain("Skonto");
        assertThat(xml(pdf)).contains("#SKONTO#TAGE=10#PROZENT=2.00#");
    }

    @ParameterizedTest
    @ValueSource(strings = { "{{SKONTO}}\nZahlbar: {{SKONTO_ZAHLBETRAG}}.",
            "{{ skonto }}\nZahlbar: {{ Skonto_Zahlbetrag }}." })
    @DisplayName("Platzhalter in der Briefvorlage: in jeder Schreibweise eingesetzt und nicht doppelt")
    void platzhalterInDerBriefvorlage(String vorlage) throws Exception {
        FormBlockRequest block = new FormBlockRequest("s", "text", 1, 50, 700, 450, 40,
                vorlage, null);

        String mit = text(controller().generatePdf(
                anfrage("RECHNUNG", new BigDecimal("2"), 10, null, List.of(block))).getBody());
        assertThat(mit).containsOnlyOnce("Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €")
                .contains("Zahlbar: 1.166,20 €.");
        assertThat(text(controller().generatePdf(anfrage("RECHNUNG", null, null, null, List.of(block))).getBody()))
                .contains("Zahlbar: .").doesNotContainIgnoringCase("{{");
    }

    @Test
    @DisplayName("Ohne Skonto steht weder im PDF noch in der E-Rechnung etwas davon")
    void ohneSkonto() throws Exception {
        byte[] pdf = controller().generateZugferdPdf(anfrage(null, null)).getBody();

        assertThat(text(pdf)).doesNotContain("Skonto");
        assertThat(xml(pdf)).doesNotContain("SKONTO");
    }

    @ParameterizedTest
    @CsvSource(value = { "-1,10", "0,10", "20.01,10", "2.005,10", "2,0", "2,366", "2,-", "-,10" }, nullValues = "-")
    @DisplayName("Ungültiges Skonto: 400 mit Meldung, nichts wird gedruckt")
    void ungueltig(BigDecimal prozent, Integer tage) throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(controller()).setControllerAdvice(new RestExceptionHandler(null)).build();
        String inhalt = JsonMapper.builderWithJackson2Defaults().build().writeValueAsString(anfrage(prozent, tage));
        for (String pfad : List.of("pdf", "zugferd-pdf")) {
            mvc.perform(post("/api/dokument-generator/" + pfad).contentType(MediaType.APPLICATION_JSON).content(inhalt))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }
}
