package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.AnalyzeResponse;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.MultiInvoiceAnalyzeResponse;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.repository.EmailAttachmentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiAnfrage;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.ki.KiFunktion;
import org.example.kalkulationsprogramm.service.ki.KiModellStufe;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;

/**
 * Baut das Auslesen der Lieferantenbelege an EINER Stelle auf: echte Ablage in einem Testordner, echter
 * JSON-Leser, echter Dokumentenabgleich; Datenbank, KI und ZUGFeRD-Leser sind Mocks.
 *
 * <p>Die Tests rufen nur die Methoden hier auf, nie die Klassen selbst. Wandert eine Methode in eine andere
 * Klasse, ändert sich deshalb nur diese hier. Die KI antwortet der Reihe nach aus {@link #kiAntwortet}; ein Aufruf
 * zu viel bricht den Test mit einem {@link AssertionError} ab.
 */
final class DokumentAnalyseTestAufbau {

    /** Ein Aufruf an die KI, so wie er beim {@link KiDienst} ankam. */
    record KiAufruf(KiModellStufe stufe, KiAnfrage anfrage, boolean inTransaktion) {

        /** Der Text neben der Datei, z. B. „Analysiere dieses Dokument.“ */
        String text() {
            return anfrage.nachrichten().getFirst().text();
        }

        String mimeType() {
            return anfrage.dateien().getFirst().mimeType();
        }

        byte[] datei() {
            return anfrage.dateien().getFirst().daten();
        }
    }

    final LieferantDokumentRepository dokumente = mock(LieferantDokumentRepository.class);
    final LieferantGeschaeftsdokumentRepository geschaeftsdaten = mock(LieferantGeschaeftsdokumentRepository.class);
    final ZugferdExtractorService zugferd = mock(ZugferdExtractorService.class);
    final KiDienst kiDienst = mock(KiDienst.class);
    final ApplicationEventPublisher ereignisse = mock(ApplicationEventPublisher.class);
    final LieferantDokumentVerknuepfungSperreRepository sperren =
            mock(LieferantDokumentVerknuepfungSperreRepository.class);
    final LieferantDokumentPositionService positionen = mock(LieferantDokumentPositionService.class);
    final BankverbindungAbgleich bankverbindungen = mock(BankverbindungAbgleich.class);

    final List<KiAufruf> kiAufrufe = new ArrayList<>();

    private final Deque<Object> kiAntworten = new ArrayDeque<>();
    private final Path ablage;
    private final AnalyseKette kette;
    private boolean transaktionLaeuft;
    private boolean mindestabstandEchtWarten;

    DokumentAnalyseTestAufbau(Path ablage) {
        this.ablage = ablage;
        JsonMapper mapper = JsonMapper.builderWithJackson2Defaults().build();
        kette = AnalyseKette.baue(mapper, dokumente, zugferd, geschaeftsdaten, kiDienst, ereignisse,
                new LieferantDokumentAbgleich(mapper, mock(GespeichertePositionen.class)), sperren, positionen,
                new LieferantDokumentPositionLeser(mapper), new TransactionTemplate(new MerkendeTransaktionen()),
                new LieferantDokumentDateiService(ablage.toString(), ablage.toString(),
                        ablage.resolve("attachments").toString(),
                        ablage.resolve("attachments").resolve("lieferanten").toString(),
                        mock(EmailAttachmentRepository.class)),
                bankverbindungen);

        lenient().when(zugferd.extract(any(), any())).thenReturn(new ZugferdDaten());
        lenient().when(dokumente.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));
        lenient().when(geschaeftsdaten.saveAndFlush(any())).thenAnswer(a -> a.getArgument(0));
        lenient().when(kiDienst.verfuegbar(KiFunktion.DOKUMENT_ANALYSE)).thenAnswer(a -> {
            if (!mindestabstandEchtWarten) {
                setzeMindestabstandZurueck();
            }
            return true;
        });
        lenient().when(kiDienst.sende(any(), any(), any())).thenAnswer(a -> {
            kiAufrufe.add(new KiAufruf(a.getArgument(1), a.getArgument(2), transaktionLaeuft));
            Object antwort = kiAntworten.poll();
            if (antwort instanceof Runnable aktion) {
                aktion.run();
                antwort = kiAntworten.poll();
            }
            return switch (antwort) {
                case null -> throw new AssertionError("Unerwarteter KI-Aufruf Nr. " + kiAufrufe.size());
                case RuntimeException fehler -> throw fehler;
                case KiErgebnis ergebnis -> ergebnis;
                default -> vollstaendig(antwort.toString());
            };
        });
    }

    // ── Aufrufe ──────────────────────────────────────────────────────────

    LieferantGeschaeftsdokument analysiere(LieferantDokument dokument) {
        return kette.service().analysiereDokument(dokument);
    }

    LieferantGeschaeftsdokument analysiere(LieferantDokument dokument, Path datei) {
        return kette.service().analysiereDokument(dokument, datei);
    }

    int verknuepfeAlle() {
        return kette.verknuepfung().relinkAlleDokumente();
    }

    int verknuepfeAlleOhneTextsuche() {
        return kette.verknuepfung().relinkAlleDokumenteOhneTextsuche();
    }

    int verknuepfeLieferant(Long lieferantId) {
        return kette.verknuepfung().relinkDokumenteByLieferant(lieferantId);
    }

    void verknuepfe(LieferantDokument dokument) {
        kette.verknuepfung().performRelink(dokument);
    }

    LieferantGeschaeftsdokument reanalysiere(Long dokumentId) {
        return kette.service().reanalysiereDokumentById(dokumentId);
    }

    /** Auslesen ohne Speichern, so wie es der E-Mail-Eingang nutzt. */
    LieferantGeschaeftsdokument liesOhneSpeichern(Path datei, String name) {
        return kette.service().analyzeAndReturnData(datei, name);
    }

    AnalyzeResponse vorschau(Path datei, String name) {
        return kette.vorschau().analyzeFile(datei, name);
    }

    List<MultiInvoiceAnalyzeResponse> vorschauMehrere(Path datei, String name) {
        return kette.vorschau().analyzeFileForMultipleInvoices(datei, name);
    }

    String rufKiMitPrompt(byte[] datei, String mimeType, String prompt) {
        return kette.kiAufruf().rufKiMitPrompt(datei, mimeType, prompt);
    }

    String rufKiMitPromptGruendlich(byte[] datei, String mimeType, String prompt) {
        return kette.kiAufruf().rufKiMitPrompt(datei, mimeType, prompt, true);
    }

    /** Wie nach fünf Sekunden Warten, weil gerade jemand anders den Beleg speichert. */
    void belegBleibtGesperrt() {
        doThrow(new CannotAcquireLockException("belegt")).when(kette.sperre()).sperreUndLadeNeu(any());
    }

    int liesPositionenNach(Long dokumentId) {
        return kette.nachlese().positionenNachlesen(dokumentId);
    }

    Path pruefePfad(Path datei, boolean tempErlaubt) {
        return kette.dateiZugriff().validiereAnalyseDateiPfad(datei, tempErlaubt);
    }

    // ── KI ───────────────────────────────────────────────────────────────

    /**
     * Die nächsten Antworten der KI: Text, {@link KiErgebnis} oder eine Ausnahme. Ein {@link Runnable}
     * davor läuft während des KI-Aufrufs.
     */
    void kiAntwortet(Object... antworten) {
        kiAntworten.addAll(Arrays.asList(antworten));
    }

    static KiErgebnis vollstaendig(String text) {
        return new KiErgebnis(text, false, KiAnbieterTyp.GEMINI, "test-modell");
    }

    static KiErgebnis abgeschnitten(String text) {
        return new KiErgebnis(text, true, KiAnbieterTyp.GEMINI, "test-modell");
    }

    void ohneKi() {
        lenient().when(kiDienst.verfuegbar(KiFunktion.DOKUMENT_ANALYSE)).thenReturn(false);
    }

    /** „Gründlich“ ist ein anderes Modell als „Standard“ – dann lohnt ein Nachversuch. */
    void mitEigenemGruendlichModell() {
        lenient().when(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.STANDARD))
                .thenReturn(Optional.of("modell-standard"));
        lenient().when(kiDienst.modell(KiFunktion.DOKUMENT_ANALYSE, KiModellStufe.GRUENDLICH))
                .thenReturn(Optional.of("modell-gruendlich"));
    }

    List<KiModellStufe> kiStufen() {
        return kiAufrufe.stream().map(KiAufruf::stufe).toList();
    }

    /** Sonst wird der Mindestabstand von 500 ms zwischen zwei KI-Aufrufen übersprungen. */
    void mitEchtemMindestabstand() {
        setzeMindestabstandZurueck();
        mindestabstandEchtWarten = true;
    }

    private static void setzeMindestabstandZurueck() {
        ReflectionTestUtils.setField(DokumentKiAufruf.class, "lastApiCallTime", 0L);
    }

    boolean transaktionLaeuft() {
        return transaktionLaeuft;
    }

    // ── Belege und Dateien ───────────────────────────────────────────────

    /** Beleg des Lieferanten 1, den die Datenbank kennt. Die Datei fehlt noch. */
    LieferantDokument beleg(long id, LieferantDokumentTyp typ, String dateiname) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(1L);
        lieferant.setLieferantenname("Musterlieferant GmbH");
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(typ);
        dokument.setLieferant(lieferant);
        dokument.setOriginalDateiname(dateiname);
        dokument.setGespeicherterDateiname(dateiname);
        lenient().when(dokumente.findById(id)).thenReturn(Optional.of(dokument));
        return dokument;
    }

    /** Beleg samt einseitiger PDF in der Ablage. */
    LieferantDokument belegMitPdf(long id, LieferantDokumentTyp typ) throws IOException {
        LieferantDokument dokument = beleg(id, typ, "beleg-" + id + ".pdf");
        pdf(dokument.getGespeicherterDateiname(), 1);
        return dokument;
    }

    static LieferantGeschaeftsdokument mitDaten(LieferantDokument dokument, String nummer, String datenquelle) {
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setId(dokument.getId());
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        daten.setDatenquelle(datenquelle);
        dokument.setGeschaeftsdaten(daten);
        return daten;
    }

    /** PDF in der Ablage; Seite 1 ist 101 Punkte breit, Seite 2 ist 102 breit … – so bleibt sie erkennbar. */
    Path pdf(String name, int seiten) throws IOException {
        try (PDDocument dokument = new PDDocument()) {
            for (int seite = 1; seite <= seiten; seite++) {
                dokument.addPage(new PDPage(new PDRectangle(100 + seite, 200)));
            }
            ByteArrayOutputStream inhalt = new ByteArrayOutputStream();
            dokument.save(inhalt);
            return datei(name, inhalt.toByteArray());
        }
    }

    Path datei(String name, byte[] inhalt) throws IOException {
        return Files.write(ablage.resolve(name), inhalt);
    }

    Path datei(String name, String inhalt) throws IOException {
        return Files.writeString(ablage.resolve(name), inhalt);
    }

    /** Muster-E-Rechnung aus den Testdaten, z. B. {@code xrechnung-cii.xml}. */
    static String musterXml(String name) throws IOException {
        return Files.readString(Path.of("src/test/resources/erechnung", name));
    }

    /** Merkt sich nur, ob gerade eine Transaktion offen ist. */
    private final class MerkendeTransaktionen implements PlatformTransactionManager {

        @Override
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            transaktionLaeuft = true;
            return mock(TransactionStatus.class);
        }

        @Override
        public void commit(TransactionStatus status) {
            transaktionLaeuft = false;
        }

        @Override
        public void rollback(TransactionStatus status) {
            transaktionLaeuft = false;
        }
    }
}
