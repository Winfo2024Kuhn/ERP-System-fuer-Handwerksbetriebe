package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.service.BelegPdfService.ErzeugtesPdf;
import org.example.kalkulationsprogramm.service.BelegPdfService.LohnquittungDaten;
import org.example.kalkulationsprogramm.service.pdf.PdfDesign;
import org.example.kalkulationsprogramm.service.pdf.PdfFirmenDesign;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lohnquittung zum Ehegattengehalt: Nachweis der pünktlichen Barzahlung fürs Finanzamt.
 * Dummy-Daten: Empfängerin Erika Musterfrau, Ersteller Max Mustermann, Musterbetrieb GmbH.
 */
class BelegPdfServiceLohnquittungTest {

    @TempDir
    Path tempDir;

    private FirmeninformationRepository firmeninformationRepository;
    private BelegPdfService service;

    @BeforeEach
    void setUp() {
        firmeninformationRepository = mock(FirmeninformationRepository.class);
        PdfFirmenDesign design = mock(PdfFirmenDesign.class);
        when(design.laden()).thenReturn(PdfDesign.aus(null, null, null));
        service = new BelegPdfService(firmeninformationRepository, design);
        ReflectionTestUtils.setField(service, "uploadPath", tempDir.toString());
        Firmeninformation firma = new Firmeninformation();
        firma.setFirmenname("Musterbetrieb GmbH");
        when(firmeninformationRepository.findFirmeninformation()).thenReturn(Optional.of(firma));
    }

    private static Mitarbeiter max() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        return m;
    }

    private String text(ErzeugtesPdf pdf) throws Exception {
        byte[] bytes = Files.readAllBytes(tempDir.resolve("belege").resolve(pdf.gespeicherterDateiname()));
        try (PdfReader reader = new PdfReader(bytes)) {
            return new PdfTextExtractor(reader).getTextFromPage(1);
        }
    }

    @Test
    void lohnquittungEnthaeltAllePflichtangaben() throws Exception {
        ErzeugtesPdf pdf = service.erzeugeLohnquittung(new LohnquittungDaten(new BigDecimal("603.00"),
                LocalDate.of(2026, 11, 2), YearMonth.of(2026, 11), "Erika Musterfrau", max()));

        String text = text(pdf);
        assertThat(text).contains("Lohnquittung")
                .contains("Musterbetrieb GmbH")
                .contains("Erika Musterfrau")
                .contains("Lohn für")
                .contains("November 2026")
                .contains("603,00 €")
                .contains("bar erhalten am")
                .contains("02.11.2026")
                .contains("Unterschrift Empfänger/in");
    }

    @Test
    void dateiLiegtUnterUuidImBelegeOrdnerMitFingerabdruck() {
        ErzeugtesPdf pdf = service.erzeugeLohnquittung(new LohnquittungDaten(new BigDecimal("603.00"),
                LocalDate.of(2026, 11, 2), YearMonth.of(2026, 11), "Erika Musterfrau", max()));

        assertThat(pdf.originalDateiname()).isEqualTo("Lohnquittung-2026-11-02.pdf");
        assertThat(pdf.gespeicherterDateiname())
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}_Lohnquittung-2026-11-02\\.pdf");
        assertThat(pdf.mimeType()).isEqualTo("application/pdf");
        assertThat(pdf.sha256()).hasSize(64);
        assertThat(tempDir.resolve("belege").resolve(pdf.gespeicherterDateiname())).exists();
    }
}
