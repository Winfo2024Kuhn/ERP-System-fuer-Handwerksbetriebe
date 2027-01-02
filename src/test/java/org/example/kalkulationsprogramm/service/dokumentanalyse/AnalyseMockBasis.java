package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.mockito.Mockito.mock;

import java.nio.file.Path;

import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/** Gemeinsame Mocks für die Tests des Auslesens; die Klassen selbst sind echt (siehe {@link AnalyseKette}). */
@ExtendWith(MockitoExtension.class)
public abstract class AnalyseMockBasis {

    @Mock protected ObjectMapper objectMapper;
    @Mock protected LieferantDokumentRepository dokumentRepository;
    @Mock protected ZugferdExtractorService zugferdExtractorService;
    @Mock protected LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    @Mock protected SystemSettingsService systemSettingsService;
    @Mock protected KiDienst kiDienst;
    @Mock protected ApplicationEventPublisher eventPublisher;
    @Mock protected org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository sperreRepository;
    @Mock protected LieferantDokumentPositionService positionService;
    @Mock protected org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich bankverbindungAbgleich;

    protected AnalyseKette kette;

    /** Ablage der Dateisuche – nie das echte uploads/ im Arbeitsverzeichnis. */
    @org.junit.jupiter.api.io.TempDir
    protected Path ablage;

    @BeforeEach
    protected void setUp() {
        kette = AnalyseKette.baue(
                objectMapper,
                dokumentRepository,
                zugferdExtractorService,
                lieferantGeschaeftsdokumentRepository,
                kiDienst,
                eventPublisher,
                new LieferantDokumentAbgleich(JsonMapper.builderWithJackson2Defaults().build(),
                        mock(GespeichertePositionen.class)),
                sperreRepository,
                positionService,
                new LieferantDokumentPositionLeser(JsonMapper.builderWithJackson2Defaults().build()),
                new org.springframework.transaction.support.TransactionTemplate(
                        mock(org.springframework.transaction.PlatformTransactionManager.class)),
                new LieferantDokumentDateiService(ablage.toString(), ablage.toString(),
                        ablage.resolve("attachments").toString(),
                        ablage.resolve("attachments").resolve("lieferanten").toString(),
                        mock(EmailAttachmentRepository.class)),
                bankverbindungAbgleich
        );
    }
}
