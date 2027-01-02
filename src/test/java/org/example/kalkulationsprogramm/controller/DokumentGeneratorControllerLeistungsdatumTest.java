package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.DocBlockRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.FormBlockRequest;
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
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung;
import org.example.kalkulationsprogramm.service.steuer.SteuerartErmittlung;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.example.kalkulationsprogramm.service.zugferd.ZugferdKaeuferErmittlung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.mustangproject.validator.ZUGFeRDValidator;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import tools.jackson.databind.json.JsonMapper;

/**
 * Leistungsdatum Ende zu Ende: Anfrage aus dem Editor → PDF und E-Rechnung (BT-72 oder BG-14), gültig
 * nach EN 16931 und mit dem eigenen Leser wieder lesbar. Nur Dummy-Daten (Max Mustermann).
 */
class DokumentGeneratorControllerLeistungsdatumTest {

    private static final String LIEFERTAG = "ActualDeliverySupplyChainEvent";
    private static final String ZEITRAUM = "BillingSpecifiedPeriod";

    @TempDir
    private Path dir;

    private record Export(String xml, String pdfText, String lesefassung) {
    }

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

    private static GeneratePdfRequest anfrage(String von, String bis, FormBlockRequest... vorlage) {
        return new GeneratePdfRequest("RECHNUNG", "Standard",
                new KopfdatenRequest("RE-2026-0042", "2026-12-20", von, bis, "Max Mustermann",
                        "Musterweg 7\n54321 Beispielstadt", "Badsanierung", "K-1001", null, null, null, null, null, 14, null, null,
                        null),
                List.of(vorlage),
                List.of(new DocBlockRequest("1", "SERVICE", null, "1", "Geländer", 1.0, "psch", 100.0, null, false,
                        null, null, null, null, null)),
                null, null, null, null, null, null, null, Steuerart.REGEL, null);
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private Export exportiere(String von, String bis) throws Exception {
        Path datei = dir.resolve("export.pdf");
        Files.write(datei, controller().generateZugferdPdf(anfrage(von, bis)).getBody());
        assertThat(new ZUGFeRDValidator().validate(datei.toString())).doesNotContain("<error")
                .doesNotContain("status=\"invalid\"").contains("<summary status=\"valid\"/>");
        String xml = new ZUGFeRDImporter(datei.toString()).getUTF8();
        return new Export(xml.replaceAll(">\\s++<", "><"), text(Files.readAllBytes(datei)),
                text(new ERechnungLesefassung().erzeuge(xml.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    @DisplayName("Ein Tag: BT-72, kein Zeitraum")
    void einTag() throws Exception {
        Export export = exportiere("2026-12-15", null);
        assertThat(export.xml()).contains("<ram:ActualDeliverySupplyChainEvent><ram:OccurrenceDateTime>"
                + "<udt:DateTimeString format=\"102\">20261215</udt:DateTimeString>").doesNotContain(ZEITRAUM);
        assertThat(export.pdfText()).contains("Leistungsdatum: 15.12.2026");
        assertThat(export.lesefassung()).contains("15.12.2026");
    }

    @Test
    @DisplayName("Zeitraum: BG-14 mit BT-73 und BT-74, kein BT-72")
    void zeitraum() throws Exception {
        Export export = exportiere("2026-12-01", "2026-12-15");
        assertThat(export.xml()).contains("<ram:BillingSpecifiedPeriod><ram:StartDateTime>"
                + "<udt:DateTimeString format=\"102\">20261201</udt:DateTimeString></ram:StartDateTime><ram:EndDateTime>"
                + "<udt:DateTimeString format=\"102\">20261215</udt:DateTimeString></ram:EndDateTime>"
                + "</ram:BillingSpecifiedPeriod>").doesNotContain(LIEFERTAG);
        // Die schmale Kopfspalte ohne Vorlage bricht den Zeitraum um
        assertThat(export.pdfText().replaceAll("\\s++", " ")).contains("Leistungsdatum: 01.12.2026 bis 15.12.2026");
        assertThat(export.lesefassung()).contains("01.12.2026 – 15.12.2026");
    }

    @Test
    @DisplayName("Nichts eingetragen: BT-72 und Zeile ohne Vorlage nennen das Rechnungsdatum")
    void nichtsEingetragen() throws Exception {
        Export export = exportiere(null, null);
        assertThat(export.xml()).contains("<ram:OccurrenceDateTime><udt:DateTimeString format=\"102\">20261220<")
                .doesNotContain(ZEITRAUM);
        assertThat(export.pdfText()).contains("Leistungsdatum: 20.12.2026");
    }

    @ParameterizedTest
    @CsvSource(value = { "2026-12-15,-,Ausgeführt [15.12.2026]", "2026-12-01,2026-12-15,Ausgeführt [01.12.2026 bis 15.12.2026]",
            "-,-,Ausgeführt []" }, nullValues = "-")
    @DisplayName("Platzhalter in der Briefvorlage: Tag, Zeitraum oder leer")
    void platzhalterInDerVorlage(String von, String bis, String erwartet) throws Exception {
        FormBlockRequest zeile = new FormBlockRequest("t1", "text", 1, 50, 100, 450, 40,
                "Ausgeführt [{{LEISTUNGSDATUM}}]", Map.of("fontSize", 10));
        FormBlockRequest tabelle = new FormBlockRequest("t2", "table", 1, 50, 300, 500, 400, "", Map.of());
        String text = text(controller().generatePdf(anfrage(von, bis, zeile, tabelle)).getBody());
        assertThat(text.replaceAll("\\s++", " ")).contains(erwartet).doesNotContain("{{");
    }

    @ParameterizedTest
    @CsvSource(value = { "-;2026-12-15;Bitte auch den Beginn der Arbeiten eintragen.",
            "2026-12-15;2026-12-01;Das Ende der Arbeiten liegt vor dem Beginn. Bitte die Daten prüfen.",
            "<script>;-;Das Leistungsdatum ist ungültig. Bitte neu eintragen." }, delimiter = ';', nullValues = "-")
    @DisplayName("Ungültige Angaben: 400 mit Meldung statt eines falschen Datums")
    void ungueltigeAngaben(String von, String bis, String meldung) throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(controller()).setControllerAdvice(new RestExceptionHandler(null)).build();
        String inhalt = JsonMapper.builderWithJackson2Defaults().build().writeValueAsString(anfrage(von, bis));
        for (String pfad : List.of("pdf", "zugferd-pdf")) {
            mvc.perform(post("/api/dokument-generator/" + pfad).contentType(MediaType.APPLICATION_JSON).content(inhalt))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(meldung));
        }
    }
}
