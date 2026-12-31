package org.example.kalkulationsprogramm.service.kasse;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.example.kalkulationsprogramm.service.BelegPdfService.ErzeugtesPdf;
import org.example.kalkulationsprogramm.service.BelegPdfService.LohnquittungDaten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Lohnquittung am Lohn-Beleg. Dummy-Person: Erika Musterfrau. */
class LohnquittungAnhangTest {

    @TempDir
    Path upload;

    private BelegPdfService pdfService;
    private LohnquittungAnhang anhang;

    @BeforeEach
    void setUp() {
        pdfService = mock(BelegPdfService.class);
        anhang = new LohnquittungAnhang(pdfService);
        ReflectionTestUtils.setField(anhang, "uploadPath", upload.toString());
    }

    private static Beleg lohn() {
        Beleg b = new Beleg();
        b.setBetragBrutto(new BigDecimal("603.00"));
        b.setBelegDatum(LocalDate.of(2026, 11, 2));
        return b;
    }

    @Test
    void quittungHaengtAmBelegUndSiehtAusWieDieKundenquittung() {
        when(pdfService.erzeugeLohnquittung(any())).thenReturn(new ErzeugtesPdf(
                "uuid_Lohnquittung-2026-11-02.pdf", "Lohnquittung-2026-11-02.pdf", "application/pdf", "a".repeat(64)));
        Beleg lohn = lohn();

        anhang.haengeAn(lohn, YearMonth.of(2026, 10), "Erika Musterfrau", new Mitarbeiter());

        assertThat(lohn.getGespeicherterDateiname()).isEqualTo("uuid_Lohnquittung-2026-11-02.pdf");
        assertThat(lohn.getOriginalDateiname()).isEqualTo("Lohnquittung-2026-11-02.pdf");
        assertThat(lohn.getMimeType()).isEqualTo("application/pdf");
        assertThat(lohn.getDateiHash()).hasSize(64);
        assertThat(lohn.getQuelle()).isEqualTo(BelegQuelle.QUITTUNG);
        ArgumentCaptor<LohnquittungDaten> daten = ArgumentCaptor.forClass(LohnquittungDaten.class);
        verify(pdfService).erzeugeLohnquittung(daten.capture());
        assertThat(daten.getValue().empfaenger()).isEqualTo("Erika Musterfrau");
        assertThat(daten.getValue().lohnFuer()).isEqualTo(YearMonth.of(2026, 10));
        assertThat(daten.getValue().betrag()).isEqualByComparingTo("603.00");
    }

    @Test
    void fehlerBeiDerPdfLaesstDieBuchungOhneDatei() {
        when(pdfService.erzeugeLohnquittung(any())).thenThrow(new RuntimeException("PDF kaputt"));
        Beleg lohn = lohn();

        anhang.haengeAn(lohn, YearMonth.of(2026, 10), "Erika Musterfrau", null);

        assertThat(lohn.getGespeicherterDateiname()).isNull();
        assertThat(lohn.getQuelle()).isEqualTo(BelegQuelle.SCAN);
    }

    @Test
    void ohneFingerabdruckWirdDieDateiVerworfen() throws Exception {
        Files.createDirectories(upload.resolve("belege"));
        Path datei = Files.writeString(upload.resolve("belege").resolve("x_Lohnquittung.pdf"), "pdf");
        when(pdfService.erzeugeLohnquittung(any())).thenReturn(new ErzeugtesPdf(
                "x_Lohnquittung.pdf", "Lohnquittung.pdf", "application/pdf", null));
        Beleg lohn = lohn();

        anhang.haengeAn(lohn, YearMonth.of(2026, 10), "Erika Musterfrau", null);

        assertThat(lohn.getGespeicherterDateiname()).isNull();
        assertThat(datei).doesNotExist();
    }
}
