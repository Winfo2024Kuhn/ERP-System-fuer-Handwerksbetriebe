package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.AbrechnungspositionRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.AbrechnungsverlaufRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.AbschlagInfoRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.DocBlockRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.GeneratePdfRequest;
import org.example.kalkulationsprogramm.controller.DokumentGeneratorController.KopfdatenRequest;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundenArt;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mustangproject.ZUGFeRD.ZUGFeRDImporter;
import org.mustangproject.validator.ZUGFeRDValidator;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Bauleistung nach § 13b UStG Ende zu Ende (Issue #566): PDF und E-Rechnung (Kategorie AE) sind
 * gültig, nennen denselben Zahlbetrag und den Pflichtsatz. Nur Dummy-Daten (Max Mustermann).
 */
class DokumentGeneratorControllerBauleistungTest {

    private static final String PFLICHTSATZ = "Steuerschuldnerschaft des Leistungsempfängers (§ 13b UStG).";
    private static final String NUMMER = "RE-2026-0042";

    @TempDir
    private Path dir;

    private static FirmeninformationDto musterbetrieb() {
        FirmeninformationDto firma = new FirmeninformationDto();
        firma.setFirmenname("Musterbetrieb GmbH");
        firma.setStrasse("Musterstraße 1");
        firma.setPlz("12345");
        firma.setOrt("Musterstadt");
        firma.setEmail("info@musterbetrieb.example");
        firma.setUstIdNr("DE123456789");
        firma.setIban("DE89 3704 0044 0532 0130 00");
        return firma;
    }

    private record Export(String xml, String bericht, String pdfText) {
    }

    /** Druckt ein gespeichertes § 13b-Dokument; Firmeneinstellung und Request sagen bewusst etwas anderes. */
    private Export exportiere(GeneratePdfRequest anfrage) throws Exception {
        Path datei = dir.resolve("export.pdf");
        Files.write(datei, controller("DE987654321").generateZugferdPdf(anfrage).getBody());
        return new Export(new ZUGFeRDImporter(datei.toString()).getUTF8(),
                new ZUGFeRDValidator().validate(datei.toString()), text(Files.readAllBytes(datei)));
    }

    private static String text(byte[] pdf) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static DokumentGeneratorController controller(String ustIdNrDesKunden) {
        Kunde kunde = new Kunde();
        kunde.setKundenart(KundenArt.FIRMA);
        kunde.setUstIdNr(ustIdNrDesKunden);
        AusgangsGeschaeftsDokument gespeichert = new AusgangsGeschaeftsDokument();
        gespeichert.setKunde(kunde);
        gespeichert.wendeSteuerartAn(Steuerart.BAULEISTUNG_13B);
        AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
        when(dokumente.findByDokumentNummer(NUMMER)).thenReturn(Optional.of(gespeichert));
        FirmeninformationService firma = mock(FirmeninformationService.class);
        when(firma.getFirmeninformation()).thenReturn(musterbetrieb());
        SteuerartErmittlung ermittlung = TestSteuer.ermittlung(Steuerart.REGEL, dokumente);
        return new DokumentGeneratorController(new RechnungPdfService(),
                new ZugferdErstellService(firma, new ZugferdKaeuferErmittlung(dokumente)),
                new ZugferdRechnungMapper(), ermittlung);
    }

    /** PDF/A-3 und EN 16931: keine Fehler, Gesamturteil gültig. */
    private static void assertGueltig(String validatorBericht) {
        assertThat(validatorBericht).doesNotContain("<error").doesNotContain("status=\"invalid\"")
                .contains("<summary status=\"valid\"/>");
    }

    private static KopfdatenRequest kopf(String nummer, Integer zahlungszielTage) {
        return new KopfdatenRequest(nummer, "2026-10-12", "2026-10-05", null, "Max Mustermann",
                "Musterweg 7\n54321 Beispielstadt", "Badsanierung", "K-1001", null, null, null, null, null,
                zahlungszielTage, null, null, null);
    }

    private static DocBlockRequest leistung(String pos, String titel, double menge, String einheit, double preis,
            Double rabatt, boolean optional) {
        return new DocBlockRequest(pos, "SERVICE", null, pos, titel, menge, einheit, preis, null, optional,
                null, null, null, rabatt, null);
    }

    private static AbrechnungsverlaufRequest verlauf(AbrechnungspositionRequest... vorher) {
        return new AbrechnungsverlaufRequest("AB-2026-0007", "Auftragsbestätigung", "2026-09-01", 2000.0,
                List.of(vorher), true, null, null, null, null);
    }

    private static GeneratePdfRequest anfrage(String typ, Double pauschalrabatt, AbrechnungsverlaufRequest verlauf,
            Double abschlag) {
        return new GeneratePdfRequest(typ, "Standard", kopf(NUMMER, 14), List.of(),
                List.of(leistung("1", "Stahltreppe", 1, "psch", 1500, null, false),
                        leistung("2", "Geländer", 2, "m", 250, null, false)),
                null, null, null, pauschalrabatt, verlauf, abschlag,
                abschlag == null ? null : new AbschlagInfoRequest("prozent", 50.0), Steuerart.REGEL, null);
    }

    private static void assertBauleistung(Export export, String zahlbetrag, String gedruckt) {
        assertGueltig(export.bericht());
        assertThat(export.xml()).contains("<ram:CategoryCode>AE</ram:CategoryCode>",
                        "<ram:ExemptionReason>" + PFLICHTSATZ + "</ram:ExemptionReason>",
                        "<ram:TaxTotalAmount currencyID=\"EUR\">0.00</ram:TaxTotalAmount>",
                        "<ram:ID schemeID=\"VA\">DE987654321</ram:ID>",
                        "<ram:DuePayableAmount>" + zahlbetrag + "</ram:DuePayableAmount>")
                .doesNotContain("<ram:CategoryCode>S</ram:CategoryCode>", "<ram:CategoryCode>E</ram:CategoryCode>",
                        "<ram:RateApplicablePercent>19");
        assertThat(export.pdfText()).contains(gedruckt).containsOnlyOnce(PFLICHTSATZ)
                .doesNotContain("Umsatzsteuer", "19 %", "MwSt");
    }

    @Test
    void rechnungAuchMitPauschalrabatt() throws Exception {
        assertBauleistung(exportiere(anfrage("RECHNUNG", null, null, null)), "2000.00", "2.000,00");
        assertBauleistung(exportiere(anfrage("RECHNUNG", 10.0, null, null)), "1800.00", "1.800,00");
    }

    @Test
    void abschlagsrechnung() throws Exception {
        assertBauleistung(exportiere(anfrage("ABSCHLAGSRECHNUNG", null, verlauf(), 1000.0)), "1000.00", "1.000,00");
    }

    @Test
    void schlussrechnungMitAbzugDerVorrechnungen() throws Exception {
        assertBauleistung(exportiere(anfrage("SCHLUSSRECHNUNG", null, verlauf(new AbrechnungspositionRequest(
                "AR-2026-0001", "ABSCHLAGSRECHNUNG", "2026-09-15", 600.0, 1)), null)), "1400.00", "1.400,00");
    }

    @Test
    void storno() throws Exception {
        Export storno = exportiere(anfrage("STORNO", null, null, null));

        assertBauleistung(storno, "2000.00", "2.000,00");
        assertThat(storno.xml()).contains("<ram:TypeCode>381</ram:TypeCode>");
    }

    /** Ohne BT-48 wäre das XML ungültig (BR-AE-02): auch Storno und Gutschrift sind nicht ausgenommen, das normale PDF geht. */
    @ParameterizedTest
    @ValueSource(strings = {"RECHNUNG", "SCHLUSSRECHNUNG", "STORNO", "GUTSCHRIFT"})
    void ohneUstIdNrDesKundenKeineERechnung_normalesPdfGeht(String typ) throws Exception {
        for (String ustIdNr : new String[] { null, " ", "DE12" }) {
            DokumentGeneratorController controller = controller(ustIdNr);

            assertThatThrownBy(() -> controller.generateZugferdPdf(anfrage(typ, null, null, null)))
                    .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                        assertThat(e.getReason())
                                .isEqualTo("Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.");
                    });
        }
        assertThat(text(controller(null).generatePdf(anfrage(typ, null, null, null)).getBody())).contains(PFLICHTSATZ);
    }
}
