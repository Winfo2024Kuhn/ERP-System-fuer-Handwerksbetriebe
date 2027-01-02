package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseKette;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Die In-Memory-Analyse des Mail-Wegs ({@code analyzeAndReturnData}) reicht für ZUGFeRD den Typ, den die
 * Datei selbst ausweist, als {@code preisTyp} bis zum Speichern durch – nicht den geratenen Anzeigetyp.
 * Selbst schreibt sie keinen Preis (es gibt noch kein gespeichertes Dokument).
 */
@ExtendWith(MockitoExtension.class)
class DokumentAnalysePreisTypTest {

    @Mock private ObjectMapper objectMapper;
    @Mock private LieferantDokumentRepository dokumentRepository;
    @Mock private ZugferdExtractorService zugferdExtractorService;
    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock private KiDienst kiDienst;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Mock private LieferantDokumentPositionService positionService;

    @TempDir
    Path ablage;

    private AnalyseKette kette;
    private Path pdf;

    @BeforeEach
    void setUp() throws Exception {
        JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
        kette = AnalyseKette.baue(objectMapper, dokumentRepository, zugferdExtractorService,
                geschaeftsdokumentRepository, kiDienst, eventPublisher, new LieferantDokumentAbgleich(mapper,
                        mock(GespeichertePositionen.class)),
                sperreRepository, positionService, new LieferantDokumentPositionLeser(mapper),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                new LieferantDokumentDateiService(ablage.toString(), ablage.toString(),
                        ablage.resolve("attachments").toString(),
                        ablage.resolve("attachments").resolve("lieferanten").toString(),
                        mock(EmailAttachmentRepository.class)),
                mock(org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich.class));
        pdf = Files.write(ablage.resolve("rechnung.pdf"), new byte[] { 0x25, 0x50, 0x44, 0x46 });
    }

    private ZugferdDaten zugferd(String typeCode) {
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer("RE-2026-0815");
        daten.setBetrag(new BigDecimal("119.00"));
        daten.setRechnungsdatum(LocalDate.of(2026, 11, 3));
        daten.setGeschaeftsdokumentart("Rechnung");
        daten.setTypeCode(typeCode);
        return daten;
    }

    @Test
    @DisplayName("ZUGFeRD mit TypeCode 380: preisTyp = Rechnung, aber noch kein Preis-Event")
    void ausgewiesenerTypWirdDurchgereicht() throws Exception {
        when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(zugferd("380"));

        LieferantGeschaeftsdokument ergebnis = kette.service().analyzeAndReturnData(pdf, "rechnung.pdf");

        assertThat(ergebnis.getPreisTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        verify(eventPublisher, never()).publishEvent(org.mockito.ArgumentMatchers.any());
    }

    @Test
    @DisplayName("ZUGFeRD ohne TypeCode: Anzeige rät „Rechnung“, für den Preis zählt das nicht")
    void ohneTypeCodeKeinPreisTyp() throws Exception {
        when(zugferdExtractorService.extract(anyString(), anyString())).thenReturn(zugferd(null));

        LieferantGeschaeftsdokument ergebnis = kette.service().analyzeAndReturnData(pdf, "rechnung.pdf");

        assertThat(ergebnis.getDetectedTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
        assertThat(ergebnis.getPreisTyp()).isNull();
    }
}
