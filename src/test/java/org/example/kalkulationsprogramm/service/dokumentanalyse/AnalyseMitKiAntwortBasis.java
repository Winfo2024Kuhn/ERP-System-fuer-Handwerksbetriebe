package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.ki.GeminiKiAnbieter;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiEinstellungen;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.ReflectionTestUtils;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Der komplette Weg bis zur KI: {@code DokumentAnalyseService.analysiereDokument()} ->
 * ZUGFeRD-Versuch (schlaegt fuer die Test-Dummy-Datei erwartungsgemaess fehl) -> KI-Fallback ->
 * {@link DokumentKiAufruf} (mit gemocktem {@code httpClient}) -> {@link KiAntwortLeser} -> Preisuebernahme.
 *
 * <p>Der {@code httpClient} ist inline gebaut und kein Konstruktor-Parameter - deshalb per Reflection ersetzt,
 * genau wie in {@code BelegKiAnalyseServiceTest}. Damit der volle JSON-Roundtrip (Request bauen, Gemini-Antwort
 * parsen, Positionen mappen) tatsaechlich laeuft statt an einem unbestueckten Mock zu scheitern, bekommt die
 * Kette hier einen echten {@link ObjectMapper} statt des Mock-Feldes der Oberklasse.
 */
public abstract class AnalyseMitKiAntwortBasis extends AnalyseMockBasis {

    protected static final String DATEINAME = "muster-dokument.pdf";
    /** Gespeicherte Dateinamen tragen Namen aus den Rechnungen (Dummy-Daten). */
    protected static final String ORIGINALNAME_MIT_NAMEN = "Rechnung_Max_Mustermann.pdf";
    protected static final String DATEINAME_MIT_NAMEN =
            "0b1c2d3e-4f50-4617-8899-aabbccddeeff_" + ORIGINALNAME_MIT_NAMEN;

    protected AnalyseKette ketteMitEchtemMapper;
    protected HttpClient httpClientMock;
    protected Path tempUploadRoot;

    @BeforeEach
    protected void baueServiceMitGemocktemHttpClientAuf() throws Exception {
        // Eigenes Upload-Verzeichnis pro Test, damit nichts im echten
        // uploads/-Ordner landet (Sperrzone fuer Commits, siehe CLAUDE.md).
        tempUploadRoot = Files.createTempDirectory("gemini-analyse-test-uploads");
        Files.createDirectories(tempUploadRoot.resolve("attachments"));
        Files.write(tempUploadRoot.resolve("attachments").resolve(DATEINAME),
                "%PDF-1.4 Dummy-Inhalt fuer den Test".getBytes());

        ketteMitEchtemMapper = baueService(new LieferantDokumentDateiService(tempUploadRoot.toString(),
                tempUploadRoot.toString(), tempUploadRoot.resolve("attachments").toString(),
                tempUploadRoot.resolve("attachments").resolve("lieferanten").toString(),
                mock(EmailAttachmentRepository.class)));
    }

    /** Service mit echtem Mapper, gemocktem {@code httpClient} und der übergebenen Dateisuche. */
    protected AnalyseKette baueService(LieferantDokumentDateiService dateiService)
            throws Exception {
        // Echte KI-Kette (Zuordnung -> Gemini-Anbieter), nur das HTTP ist gemockt.
        httpClientMock = mock(HttpClient.class);
        GeminiKiAnbieter gemini = new GeminiKiAnbieter(JsonMapper.builderWithJackson2Defaults().build(),
                "gemini-flash", "gemini-flash", "gemini-pro");
        ReflectionTestUtils.setField(gemini, "httpClient", httpClientMock);
        KiDienst echterKiDienst = new KiDienst(List.of(gemini), new KiEinstellungen(systemSettingsService,
                mock(MailSecretService.class), mock(org.springframework.core.env.Environment.class)));
        return AnalyseKette.baue(
                JsonMapper.builderWithJackson2Defaults().build(),
                dokumentRepository,
                zugferdExtractorService,
                lieferantGeschaeftsdokumentRepository,
                echterKiDienst,
                eventPublisher,
                new LieferantDokumentAbgleich(JsonMapper.builderWithJackson2Defaults().build(),
                    mock(GespeichertePositionen.class)),
                sperreRepository,
                positionService,
                new LieferantDokumentPositionLeser(JsonMapper.builderWithJackson2Defaults().build()),
                new org.springframework.transaction.support.TransactionTemplate(
                        mock(org.springframework.transaction.PlatformTransactionManager.class)),
                dateiService,
                bankverbindungAbgleich);
    }

    @AfterEach
    protected void raeumeTempVerzeichnisAuf() throws Exception {
        if (tempUploadRoot == null) {
            return;
        }
        try (var dateien = Files.walk(tempUploadRoot)) {
            dateien.sorted(java.util.Comparator.reverseOrder()).forEach(pfad -> pfad.toFile().delete());
        }
    }

    protected LieferantDokument musterDokument(long id) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        lieferant.setLieferantenname("Musterlieferant GmbH");
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname(DATEINAME);
        dokument.setGespeicherterDateiname(DATEINAME);
        return dokument;
    }

    protected LieferantGeschaeftsdokument vorhandeneDaten(LieferantDokument dokument) {
        LieferantGeschaeftsdokument vorhanden = new LieferantGeschaeftsdokument();
        vorhanden.setDokument(dokument);
        dokument.setGeschaeftsdaten(vorhanden);
        return vorhanden;
    }

    protected HttpResponse<String> antwort(String text, String finishReason) throws Exception {
        ObjectMapper baumapper = JsonMapper.builderWithJackson2Defaults().build();
        var envelope = baumapper.createObjectNode();
        var kandidat = envelope.putArray("candidates").addObject();
        kandidat.putObject("content").putArray("parts").addObject().put("text", text);
        kandidat.put("finishReason", finishReason);
        @SuppressWarnings("unchecked")
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(baumapper.writeValueAsString(envelope));
        return response;
    }

    /**
     * Stellt Repository- und API-Antworten so bereit, dass
     * {@code analysiereDokument()} den KI-Zweig durchlaeuft: kein
     * ZUGFeRD/XML-Treffer (Dummy-Datei), Gemini-API antwortet mit
     * {@code analyseJson}.
     */
    protected void stelleKiAntwortBereit(LieferantDokument dokument, String analyseJson) throws Exception {
        stelleRepositoriesBereit(dokument);

        String antwortEnvelope = baueGeminiAntwortEnvelope(analyseJson);
        @SuppressWarnings("unchecked")
        HttpResponse<String> httpResponse = mock(HttpResponse.class);
        when(httpResponse.statusCode()).thenReturn(200);
        when(httpResponse.body()).thenReturn(antwortEnvelope);
        when(httpClientMock.<String>send(any(HttpRequest.class), any())).thenReturn(httpResponse);
    }

    protected void stelleRepositoriesBereit(LieferantDokument dokument) {
        when(dokumentRepository.findById(dokument.getId())).thenReturn(Optional.of(dokument));
        when(systemSettingsService.getGeminiApiKey()).thenReturn("dummy-test-key");
        when(dokumentRepository.saveAndFlush(any(LieferantDokument.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(lieferantGeschaeftsdokumentRepository.saveAndFlush(any(LieferantGeschaeftsdokument.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    /**
     * Baut die Huelle, in der Gemini seine Antwort verpackt (candidates ->
     * content -> parts -> text), mit {@code analyseJsonText} als Inhalt des
     * text-Feldes - unabhaengig vom (gemockten) {@code objectMapper} der
     * Service-Instanz.
     */
    private String baueGeminiAntwortEnvelope(String analyseJsonText) throws Exception {
        ObjectMapper baumapper = JsonMapper.builderWithJackson2Defaults().build();
        var envelope = baumapper.createObjectNode();
        var content = envelope.putArray("candidates").addObject().putObject("content");
        content.putArray("parts").addObject().put("text", analyseJsonText);
        return baumapper.writeValueAsString(envelope);
    }
}
