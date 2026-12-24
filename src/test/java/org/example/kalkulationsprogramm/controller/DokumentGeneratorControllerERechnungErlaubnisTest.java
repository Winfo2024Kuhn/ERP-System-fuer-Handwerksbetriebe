package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.example.kalkulationsprogramm.controller.advice.RestExceptionHandler;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.mapper.ZugferdRechnungMapper;
import org.example.kalkulationsprogramm.service.RechnungPdfService;
import org.example.kalkulationsprogramm.service.ZugferdErstellService;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * {@code /zugferd-pdf} lehnt Angebote, Auftragsbestätigungen und Entwürfe ab, bevor irgendetwas
 * erzeugt wird; {@code /pdf} und {@code /preview} drucken sie weiter. Nur Dummy-Daten.
 */
class DokumentGeneratorControllerERechnungErlaubnisTest {

    private static final String NUR_RECHNUNGEN = "Eine E-Rechnung gibt es nur für Rechnungen, Gutschriften und "
            + "Stornos. Nimm bitte das normale PDF.";
    private static final String KEIN_ENTWURF = "Aus einem Entwurf lässt sich keine E-Rechnung erstellen. "
            + "Nimm bitte das normale PDF.";
    /** So kennzeichnet der Editor Entwurf und Vorschau. */
    private static final String WASSERZEICHEN = """
            {"id":"watermark","type":"watermark","page":1,"x":100,"y":300,"width":400,"height":200,"content":"ENTWURF"}""";

    private final RechnungPdfService pdfService = mock(RechnungPdfService.class);
    private final ZugferdErstellService erstellService = mock(ZugferdErstellService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new DokumentGeneratorController(pdfService,
                    erstellService, new ZugferdRechnungMapper(), TestSteuer.ermittlung(Steuerart.REGEL)))
            .setControllerAdvice(new RestExceptionHandler(null)).build();

    @TempDir
    private Path dir;

    private ResultActions sende(String pfad, String dokumentTyp, String layoutBlocks) throws Exception {
        String typ = dokumentTyp == null ? "null" : "\"" + dokumentTyp + "\"";
        return mvc.perform(post("/api/dokument-generator/" + pfad).contentType(MediaType.APPLICATION_JSON).content("""
                {"dokumentTyp":%s,"layoutBlocks":[%s],"kopfdaten":{"dokumentnummer":"2026-0042",
                 "rechnungsDatum":"2026-12-20","kundenName":"Max Mustermann"},
                 "contentBlocks":[{"id":"1","type":"SERVICE","pos":"1","title":"Geländer","quantity":1,"price":100}]}
                """.formatted(typ, layoutBlocks)));
    }

    private void assertAbgelehnt(String dokumentTyp, String layoutBlocks, String meldung) throws Exception {
        sende("zugferd-pdf", dokumentTyp, layoutBlocks).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(meldung));
        verifyNoInteractions(pdfService, erstellService);
    }

    @ParameterizedTest
    @ValueSource(strings = { "RECHNUNG", "TEILRECHNUNG", "ABSCHLAGSRECHNUNG", "SCHLUSSRECHNUNG", "GUTSCHRIFT", "STORNO" })
    void rechnungenGutschriftUndStornoBekommenEineERechnung_alsEntwurfNicht(String dokumentTyp) throws Exception {
        assertAbgelehnt(dokumentTyp, WASSERZEICHEN, KEIN_ENTWURF);

        when(pdfService.generatePdfBytes(any())).thenReturn(new byte[] { 1 });
        when(erstellService.erzeuge(anyString(), any())).thenReturn(Files.write(dir.resolve("e.pdf"), new byte[] { 2 }));
        sende("zugferd-pdf", dokumentTyp, "").andExpect(status().isOk()).andExpect(content().bytes(new byte[] { 2 }));
    }

    /** Der Drucker nimmt Kennung oder Typ als Wasserzeichen; die Sperre muss dieselbe Regel haben. */
    @ParameterizedTest
    @ValueSource(strings = { "\"id\":\"watermark\",\"type\":\"text\"", "\"id\":\"watermark\"",
            "\"id\":\"w1\",\"type\":\"watermark\"" })
    void wasserzeichenZaehltAuchNurAnKennungOderTyp(String kennzeichen) throws Exception {
        assertAbgelehnt("RECHNUNG", "{" + kennzeichen
                + ",\"page\":1,\"x\":100,\"y\":300,\"width\":400,\"height\":200,\"content\":\"ENTWURF\"}", KEIN_ENTWURF);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "ANGEBOT", "NACHTRAGSANGEBOT", "AUFTRAGSBESTAETIGUNG", "ZAHLUNGSERINNERUNG",
            "ERSTE_MAHNUNG", "ZWEITE_MAHNUNG", "UNBEKANNT" })
    void andereArtenBekommenKeine_auchNichtAlsEntwurf(String dokumentTyp) throws Exception {
        assertAbgelehnt(dokumentTyp, "", NUR_RECHNUNGEN);
        assertAbgelehnt(dokumentTyp, WASSERZEICHEN, NUR_RECHNUNGEN);
    }

    @Test
    void normalesPdfUndVorschauGehenFuerAngebotUndEntwurfWeiter() throws Exception {
        when(pdfService.generatePdfBytes(any())).thenReturn(new byte[] { 1 });

        for (String pfad : new String[] { "pdf", "preview" }) {
            sende(pfad, "ANGEBOT", "").andExpect(status().isOk()).andExpect(content().bytes(new byte[] { 1 }));
            sende(pfad, "RECHNUNG", WASSERZEICHEN).andExpect(status().isOk());
        }
        verify(pdfService, org.mockito.Mockito.times(4)).generatePdfBytes(any());
        verifyNoInteractions(erstellService);
    }
}
