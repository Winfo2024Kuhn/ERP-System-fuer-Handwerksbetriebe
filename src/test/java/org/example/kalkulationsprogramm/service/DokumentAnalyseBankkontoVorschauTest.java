package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.MultiInvoiceAnalyzeResponse;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBankverbindung;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

/** Hochladen von Hand: Die Vorschau reicht das gelesene Bankkonto an den Dialog weiter (Dummy-IBANs). */
class DokumentAnalyseBankkontoVorschauTest {

    private static final String IBAN = "DE02120300000000202051";
    private static final String IBAN_ZWEI = "DE89370400440532013000";

    @TempDir
    Path ordner;

    private final ZugferdExtractorService zugferd = mock(ZugferdExtractorService.class);
    private DokumentAnalyseService service;

    @BeforeEach
    void setUp() {
        JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
        service = spy(new DokumentAnalyseService(mapper, mock(LieferantDokumentRepository.class), zugferd,
                mock(LieferantGeschaeftsdokumentRepository.class), mock(KiDienst.class),
                mock(ApplicationEventPublisher.class), new LieferantDokumentAbgleich(mapper,
                        mock(GespeichertePositionen.class)),
                mock(LieferantDokumentVerknuepfungSperreRepository.class),
                mock(LieferantDokumentPositionService.class), new LieferantDokumentPositionLeser(mapper),
                new TransactionTemplate(mock(PlatformTransactionManager.class)),
                new LieferantDokumentDateiService(ordner.toString(), ordner.toString(),
                        ordner.resolve("attachments").toString(),
                        ordner.resolve("attachments").resolve("lieferanten").toString(),
                        mock(EmailAttachmentRepository.class)),
                mock(BankverbindungAbgleich.class)));
        lenient().when(zugferd.extract(any(), any())).thenReturn(new ZugferdDaten());
    }

    private Path pdf(int seiten) throws Exception {
        Path datei = ordner.resolve("rechnung.pdf");
        try (PDDocument dokument = new PDDocument()) {
            for (int i = 0; i < seiten; i++) {
                dokument.addPage(new PDPage());
            }
            dokument.save(datei.toFile());
        }
        return datei;
    }

    private void kiAntwortet(String json) {
        doReturn(json).when(service).rufKiMitPrompt(any(byte[].class), any(), any());
    }

    private void zugferdMitKonto() {
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer("RE-2026-0001");
        daten.setBankverbindung(new ERechnungBankverbindung(IBAN, "BYLADEM1001", "Musterlieferant GmbH"));
        when(zugferd.extract(any(), any())).thenReturn(daten);
    }

    private static List<BankkontoDto> konten(List<MultiInvoiceAnalyzeResponse> ergebnisse) {
        return ergebnisse.stream().map(e -> e.getAnalyzeResponse().getBankkonto()).toList();
    }

    @Test
    @DisplayName("ZUGFeRD-PDF ohne KI: Konto aus der eingebetteten XML")
    void zugferdOhneKi() throws Exception {
        zugferdMitKonto();
        kiAntwortet(null);

        assertThat(konten(service.analyzeFileForMultipleInvoices(pdf(1), "rechnung.pdf")))
                .containsExactly(new BankkontoDto(IBAN, "BYLADEM1001", "Musterlieferant GmbH", "ZUGFERD"));
    }

    @Test
    @DisplayName("XRechnung: Konto aus der XML")
    void xrechnung() throws Exception {
        Path xml = Files.copy(Path.of("src/test/resources/erechnung/xrechnung-cii.xml"), ordner.resolve("rechnung.xml"));

        assertThat(konten(service.analyzeFileForMultipleInvoices(xml, "rechnung.xml")))
                .containsExactly(new BankkontoDto(IBAN, null, "Musterlieferant GmbH", "XRECHNUNG"));
    }

    @Test
    @DisplayName("Mehrere Rechnungen in einer PDF: jede bekommt ihr eigenes Konto, ohne IBAN keins")
    void mehrereRechnungen() throws Exception {
        kiAntwortet("""
                [{"seiten":"1","dokumentNummer":"A","iban":"%s","bic":null,"kontoinhaber":"Max Mustermann"},
                 {"seiten":"2","dokumentNummer":"B","iban":"%s"},
                 {"seiten":"3","dokumentNummer":"C","iban":null}]""".formatted(IBAN, IBAN_ZWEI));

        assertThat(konten(service.analyzeFileForMultipleInvoices(pdf(3), "rechnung.pdf"))).containsExactly(
                new BankkontoDto(IBAN, null, "Max Mustermann", "KI"), new BankkontoDto(IBAN_ZWEI, null, null, "KI"), null);
    }

    @Test
    @DisplayName("Eine ZUGFeRD-Rechnung, von der KI gelesen: das genaue Konto aus der XML gewinnt")
    void eingebetteteXmlGewinntGegenKi() throws Exception {
        zugferdMitKonto();
        kiAntwortet("[{\"seiten\":\"1\",\"dokumentNummer\":\"RE-2026-0001\",\"iban\":\"DE02 1203 verlesen\"}]");

        assertThat(konten(service.analyzeFileForMultipleInvoices(pdf(1), "rechnung.pdf")))
                .containsExactly(new BankkontoDto(IBAN, "BYLADEM1001", "Musterlieferant GmbH", "ZUGFERD"));
    }
}
