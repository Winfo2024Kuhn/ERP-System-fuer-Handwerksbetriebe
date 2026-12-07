package org.example.kalkulationsprogramm.service;

import tools.jackson.databind.ObjectMapper;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungDateiablage;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.example.kalkulationsprogramm.service.bwa.BwaDateiZugriff;
import org.example.kalkulationsprogramm.service.bwa.BwaLeseService;
import tools.jackson.databind.json.JsonMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.kalkulationsprogramm.domain.*;
import org.example.kalkulationsprogramm.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * Tests für die KI-gestützte Verarbeitung von Steuerberater-E-Mails:
 * Sammel-PDF-Split, Mitarbeiter-Zuweisung und Korrektur-Ersetzung.
 */
@ExtendWith(MockitoExtension.class)
class SteuerberaterEmailProcessingServiceTest {

    @Mock
    private SteuerberaterAbsenderErkennung absenderErkennung;
    @Mock
    private MitarbeiterRepository mitarbeiterRepository;
    @Mock
    private LohnabrechnungRepository lohnabrechnungRepository;
    @Mock
    private BwaUploadRepository bwaUploadRepository;
    @Mock
    private BwaDateiZugriff bwaDateien;
    @Mock
    private BwaLeseService bwaLeseService;
    @Mock
    private EmailRepository emailRepository;
    @Mock
    private DokumentAnalyseService dokumentAnalyseService;
    @Mock
    private LohnabrechnungFassungRepository fassungRepository;
    private final ObjectMapper objectMapper = JsonMapper.builderWithJackson2Defaults().build();

    private SteuerberaterEmailProcessingService service;

    @TempDir
    Path mailAttachmentDir;

    @TempDir
    Path lohnabrechnungDir;

    private SteuerberaterKontakt steuerberater;
    private Mitarbeiter max;
    private Mitarbeiter erika;
    private Email email;
    private EmailAttachment attachment;

    @BeforeEach
    void setUp() throws Exception {
        // Ablagen echt verdrahtet, damit Split, Zuordnung und Speichern mitgeprüft werden
        LohnabrechnungDateiablage dateiablage =
                new LohnabrechnungDateiablage(lohnabrechnungDir.toString(), lohnabrechnungDir.toString());
        LohnabrechnungFassungen fassungen = new LohnabrechnungFassungen(fassungRepository, lohnabrechnungRepository,
                dateiablage, Clock.fixed(Instant.parse("2026-06-10T08:00:00Z"), ZoneId.of("Europe/Berlin")));
        SteuerberaterLohnabrechnungAblage lohnabrechnungAblage = new SteuerberaterLohnabrechnungAblage(
                mitarbeiterRepository, lohnabrechnungRepository, dateiablage, fassungen);
        SteuerberaterBwaAblage bwaAblage = new SteuerberaterBwaAblage(bwaUploadRepository, bwaDateien, bwaLeseService);
        service = new SteuerberaterEmailProcessingService(absenderErkennung, lohnabrechnungAblage, bwaAblage,
                emailRepository, lohnabrechnungRepository, dokumentAnalyseService, objectMapper,
                mailAttachmentDir.toString());

        steuerberater = new SteuerberaterKontakt();
        steuerberater.setName("Steuerkanzlei Test");
        steuerberater.setEmail("kanzlei@steuerkanzlei-test.example");
        steuerberater.setAktiv(true);
        steuerberater.setAutoProcessEmails(true);

        max = new Mitarbeiter();
        ReflectionTestUtils.setField(max, "id", 1L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setAktiv(true);

        erika = new Mitarbeiter();
        ReflectionTestUtils.setField(erika, "id", 2L);
        erika.setVorname("Erika");
        erika.setNachname("Musterfrau");
        erika.setAktiv(true);

        // Zweiseitige Test-PDF als E-Mail-Anhang ablegen
        byte[] pdf = erzeugePdf(2);
        Files.write(mailAttachmentDir.resolve("stored-uuid.pdf"), pdf);

        attachment = new EmailAttachment();
        attachment.setOriginalFilename("2026-05.pdf"); // bewusst OHNE "lohn"-Keyword
        attachment.setStoredFilename("stored-uuid.pdf");

        email = new Email();
        ReflectionTestUtils.setField(email, "id", 42L);
        email.setFromAddress("kanzlei@steuerkanzlei-test.example");
        email.getAttachments().add(attachment);
    }

    private byte[] erzeugePdf(int seiten) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < seiten; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private void mockSteuerberaterErkannt() {
        when(absenderErkennung.erkenne("kanzlei@steuerkanzlei-test.example"))
                .thenReturn(Optional.of(steuerberater));
    }

    /**
     * Regressionstest: PDFs ohne "lohn"-Keyword im Dateinamen wurden früher
     * komplett übersprungen – jetzt klassifiziert die KI jede Steuerberater-PDF.
     */
    @Test
    void sammelPdfOhneKeywordWirdGesplittetUndProMitarbeiterZugewiesen() {
        mockSteuerberaterErkannt();
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika));
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(false);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonat(anyLong(), any(), any()))
                .thenReturn(Optional.empty());
        when(dokumentAnalyseService.rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean()))
                .thenReturn("""
                        {
                          "dokumentTyp": "LOHNABRECHNUNG",
                          "abrechnungen": [
                            {"mitarbeiterName": "Max Mustermann", "seiten": "1", "monat": 5, "jahr": 2026,
                             "bruttolohn": 2500.00, "nettolohn": 1800.50},
                            {"mitarbeiterName": "Erika Musterfrau", "seiten": "2", "monat": 5, "jahr": 2026,
                             "bruttolohn": 3000.00, "nettolohn": 2100.00}
                          ]
                        }
                        """);

        boolean verarbeitet = service.processSteuerberaterEmail(email);

        assertThat(verarbeitet).isTrue();
        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository, times(2)).save(captor.capture());

        List<Lohnabrechnung> gespeichert = captor.getAllValues();
        assertThat(gespeichert).extracting(la -> la.getMitarbeiter().getNachname())
                .containsExactlyInAnyOrder("Mustermann", "Musterfrau");
        assertThat(gespeichert).allSatisfy(la -> {
            assertThat(la.getJahr()).isEqualTo(2026);
            assertThat(la.getMonat()).isEqualTo(5);
            assertThat(la.getStatus()).isEqualTo(LohnabrechnungStatus.ANALYSIERT);
            // Jede Abrechnung bekommt ihre eigene gesplittete Teil-PDF (1 Seite)
            Path teilPdf = lohnabrechnungDir.resolve(la.getGespeicherterDateiname());
            assertThat(teilPdf).exists();
            try (PDDocument teil = Loader.loadPDF(teilPdf.toFile())) {
                assertThat(teil.getNumberOfPages()).isEqualTo(1);
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    /**
     * Die KI liefert unlesbare Beträge als null oder als deutschen Text. Seit Jackson 3
     * wirft {@code decimalValue()} dabei – dann brach die Schleife beim ersten Mitarbeiter
     * ab und die übrigen fehlten dauerhaft. Jetzt: Betrag leer bzw. gelesen, alle gespeichert.
     */
    @Test
    void betraegeAlsNullOderTextBrechenDieSammelPdfNichtAb() {
        mockSteuerberaterErkannt();
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika));
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(false);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonat(anyLong(), any(), any()))
                .thenReturn(Optional.empty());
        when(dokumentAnalyseService.rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean()))
                .thenReturn("""
                        {
                          "dokumentTyp": "LOHNABRECHNUNG",
                          "abrechnungen": [
                            {"mitarbeiterName": "Max Mustermann", "seiten": "1", "monat": 5, "jahr": 2026,
                             "bruttolohn": null, "nettolohn": "1.800,50"},
                            {"mitarbeiterName": "Erika Musterfrau", "seiten": "2", "monat": 5, "jahr": 2026,
                             "bruttolohn": "3.000,00 EUR", "nettolohn": "unleserlich"}
                          ]
                        }
                        """);

        assertThat(service.processSteuerberaterEmail(email)).isTrue();

        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository, times(2)).save(captor.capture());
        Lohnabrechnung maxAbrechnung = captor.getAllValues().stream()
                .filter(la -> la.getMitarbeiter().getNachname().equals("Mustermann")).findFirst().orElseThrow();
        Lohnabrechnung erikaAbrechnung = captor.getAllValues().stream()
                .filter(la -> la.getMitarbeiter().getNachname().equals("Musterfrau")).findFirst().orElseThrow();
        assertThat(maxAbrechnung.getBruttolohn()).isNull();
        assertThat(maxAbrechnung.getNettolohn()).isEqualByComparingTo("1800.50");
        assertThat(erikaAbrechnung.getBruttolohn()).isEqualByComparingTo("3000.00");
        assertThat(erikaAbrechnung.getNettolohn()).isNull();
    }

    /**
     * Korrektur-Mail: Der Steuerberater schickt eine geänderte Abrechnung für
     * denselben Monat – der alte Eintrag wird aktualisiert, nicht dupliziert. Der bisherige Stand (auch
     * eine von Hand korrigierte Abrechnung) bleibt als Fassung erhalten; keine Datei wird gelöscht.
     */
    @Test
    void korrekturMailErsetztBestehendeAbrechnungDesselbenMonats() throws Exception {
        mockSteuerberaterErkannt();
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max));
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(false);

        // Bestehende Abrechnung mit alter Split-Datei
        Files.write(lohnabrechnungDir.resolve("alte-version.pdf"), new byte[]{9});
        Lohnabrechnung bestehend = new Lohnabrechnung();
        ReflectionTestUtils.setField(bestehend, "id", 7L);
        bestehend.setMitarbeiter(max);
        bestehend.setJahr(2026);
        bestehend.setMonat(5);
        bestehend.setGespeicherterDateiname("alte-version.pdf");
        bestehend.setOriginalDateiname("korrigiert.pdf");
        bestehend.setStatus(LohnabrechnungStatus.VON_HAND);
        bestehend.setBruttolohn(new BigDecimal("2500.00"));
        bestehend.setNettolohn(new BigDecimal("1800.00"));
        when(fassungRepository.save(any(LohnabrechnungFassung.class))).thenAnswer(a -> a.getArgument(0));
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonat(1L, 2026, 5))
                .thenReturn(Optional.of(bestehend));

        when(dokumentAnalyseService.rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean()))
                .thenReturn("""
                        {
                          "dokumentTyp": "LOHNABRECHNUNG",
                          "abrechnungen": [
                            {"mitarbeiterName": "Max Mustermann", "seiten": "1-2", "monat": 5, "jahr": 2026,
                             "bruttolohn": 2600.00, "nettolohn": 1900.00}
                          ]
                        }
                        """);

        service.processSteuerberaterEmail(email);

        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository).save(captor.capture());

        Lohnabrechnung aktualisiert = captor.getValue();
        assertThat(aktualisiert.getId()).isEqualTo(7L); // gleiche Entity, kein Duplikat
        assertThat(aktualisiert.getBruttolohn()).isEqualByComparingTo("2600.00");
        assertThat(aktualisiert.getGespeicherterDateiname()).isNotEqualTo("alte-version.pdf");
        // Alter Stand als Fassung gesichert, alte Datei bleibt liegen
        ArgumentCaptor<LohnabrechnungFassung> fassung = ArgumentCaptor.forClass(LohnabrechnungFassung.class);
        verify(fassungRepository).save(fassung.capture());
        assertThat(fassung.getValue().getLohnabrechnung()).isSameAs(bestehend);
        assertThat(fassung.getValue().getGespeicherterDateiname()).isEqualTo("alte-version.pdf");
        assertThat(fassung.getValue().getOriginalDateiname()).isEqualTo("korrigiert.pdf");
        assertThat(fassung.getValue().getBruttolohn()).isEqualByComparingTo("2500.00");
        assertThat(fassung.getValue().getNettolohn()).isEqualByComparingTo("1800.00");
        assertThat(fassung.getValue().getErsetztVon()).isEqualTo("Steuerberater");
        assertThat(lohnabrechnungDir.resolve("alte-version.pdf")).exists();
    }

    /**
     * Idempotenz (Backfill): dieselbe E-Mail + Datei wird nicht doppelt importiert.
     */
    @Test
    void bereitsImportierteAnhaengeWerdenUebersprungen() {
        mockSteuerberaterErkannt();
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(42L, "2026-05.pdf"))
                .thenReturn(true);

        service.processSteuerberaterEmail(email);

        verify(dokumentAnalyseService, never()).rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean());
        verify(lohnabrechnungRepository, never()).save(any());
    }

    /**
     * Nicht zuordenbare Segmente dürfen keine Abrechnung erzeugen,
     * die zuordenbaren aber schon.
     */
    @Test
    void unbekannterMitarbeiterWirdUebersprungenAndereTrotzdemAngelegt() {
        mockSteuerberaterErkannt();
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max));
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(false);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonat(anyLong(), any(), any()))
                .thenReturn(Optional.empty());
        when(dokumentAnalyseService.rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean()))
                .thenReturn("""
                        {
                          "dokumentTyp": "LOHNABRECHNUNG",
                          "abrechnungen": [
                            {"mitarbeiterName": "Max Mustermann", "seiten": "1", "monat": 5, "jahr": 2026},
                            {"mitarbeiterName": "Unbekannte Person", "seiten": "2", "monat": 5, "jahr": 2026}
                          ]
                        }
                        """);

        service.processSteuerberaterEmail(email);

        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository, times(1)).save(captor.capture());
        assertThat(captor.getValue().getMitarbeiter().getNachname()).isEqualTo("Mustermann");
    }

    /**
     * Als SONSTIGES klassifizierte PDFs (z.B. Honorarrechnung der Kanzlei)
     * erzeugen keine Lohnabrechnung.
     */
    @Test
    void sonstigePdfsErzeugenKeineLohnabrechnung() {
        mockSteuerberaterErkannt();
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(false);
        when(dokumentAnalyseService.rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean()))
                .thenReturn("{\"dokumentTyp\": \"SONSTIGES\", \"abrechnungen\": []}");

        service.processSteuerberaterEmail(email);

        verify(lohnabrechnungRepository, never()).save(any());
    }

    /**
     * E-Mails fremder Absender werden nicht als Steuerberater-Mail verarbeitet.
     */
    @Test
    void fremdeAbsenderWerdenIgnoriert() {
        when(absenderErkennung.erkenne("max.mustermann@example.com")).thenReturn(Optional.empty());
        email.setFromAddress("max.mustermann@example.com");

        boolean verarbeitet = service.processSteuerberaterEmail(email);

        assertThat(verarbeitet).isFalse();
        assertThat(email.getSteuerberater()).isNull();
        verify(emailRepository, never()).save(any());
        verifyNoInteractions(dokumentAnalyseService);
    }

    /**
     * Erkannte Steuerberater-Mail wird dem Steuerberater zugeordnet und gespeichert.
     */
    @Test
    void erkannteMailWirdDemSteuerberaterZugeordnet() {
        mockSteuerberaterErkannt();
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(true); // Verarbeitung selbst hier nicht relevant

        assertThat(service.processSteuerberaterEmail(email)).isTrue();

        assertThat(email.getSteuerberater()).isSameAs(steuerberater);
        verify(emailRepository).save(email);
    }

    /**
     * BWA-Dateiname geht ohne Klassifizierungs-Aufruf direkt an die BWA-Ablage.
     */
    @Test
    void bwaDateinameGehtDirektZurBwaAblage() {
        mockSteuerberaterErkannt();
        attachment.setOriginalFilename("BWA_2026-05.pdf");
        when(bwaUploadRepository.existsBySourceEmailIdAndOriginalDateiname(42L, "BWA_2026-05.pdf"))
                .thenReturn(true);

        assertThat(service.processSteuerberaterEmail(email)).isTrue();

        verifyNoInteractions(dokumentAnalyseService);
        verify(lohnabrechnungRepository, never()).existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString());
    }

    /**
     * Ohne verwertbare KI-Antwort rettet der Dateiname eine Lohnabrechnung:
     * ganze PDF, Mitarbeiter und Monat aus dem Namen.
     */
    @Test
    void ohneKiAntwortRettetDerDateinameDieLohnabrechnung() {
        mockSteuerberaterErkannt();
        attachment.setOriginalFilename("Lohn_Mustermann_2026-04.pdf");
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max));
        when(lohnabrechnungRepository.existsBySourceEmailIdAndOriginalDateiname(anyLong(), anyString()))
                .thenReturn(false);
        when(lohnabrechnungRepository.findByMitarbeiterIdAndJahrAndMonat(1L, 2026, 4))
                .thenReturn(Optional.empty());
        when(dokumentAnalyseService.rufKiMitPrompt(any(), anyString(), anyString(), anyBoolean()))
                .thenReturn("kein JSON");

        service.processSteuerberaterEmail(email);

        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository).save(captor.capture());
        Lohnabrechnung la = captor.getValue();
        assertThat(la.getMitarbeiter()).isSameAs(max);
        assertThat(la.getJahr()).isEqualTo(2026);
        assertThat(la.getMonat()).isEqualTo(4);
        assertThat(la.getBruttolohn()).isNull();
        assertThat(lohnabrechnungDir.resolve(la.getGespeicherterDateiname())).exists();
    }

    /**
     * Der Vorjahresvergleich vom Steuerberater ist eine BWA-Auswertung: Er geht am Dateinamen
     * direkt an die BWA-Ablage, ohne dass die Datei zur Klassifizierung an eine KI geht.
     */
    @Test
    void vorjahresvergleichGehtOhneKiZurBwaAblage() {
        mockSteuerberaterErkannt();
        attachment.setOriginalFilename("1234_567_2026_Vorjahresvergleich.pdf");
        when(bwaUploadRepository.existsBySourceEmailIdAndOriginalDateiname(42L, "1234_567_2026_Vorjahresvergleich.pdf"))
                .thenReturn(true);

        assertThat(service.processSteuerberaterEmail(email)).isTrue();

        verifyNoInteractions(dokumentAnalyseService);
    }

    /**
     * Rückwirkender Scan über alte Mails ({@code POST /api/emails/scan-steuerberater}): Eine BWA
     * wird nur lokal gelesen, nie per KI (BACKEND_ARCH.md: Nachläufe über Altbestand ohne KI).
     */
    @Test
    void nachlaufUeberAlteMailsLiestBwaOhneKi() {
        mockSteuerberaterErkannt();
        attachment.setOriginalFilename("BWA_2026-05.pdf");
        when(bwaDateien.lies(any())).thenReturn(Optional.of(new byte[]{1}));
        when(bwaLeseService.lies(any(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(new BwaLeseService.Kopfdaten(2026, 5));

        assertThat(service.processSteuerberaterEmail(email, false)).isTrue();

        verify(bwaLeseService).lies(any(), any(), org.mockito.ArgumentMatchers.eq(false));
    }

    /** Eine frisch eingetroffene Mail darf die BWA (mit Zustimmung) per KI lesen lassen. */
    @Test
    void frischeMailDarfBwaPerKiLesen() {
        mockSteuerberaterErkannt();
        attachment.setOriginalFilename("BWA_2026-05.pdf");
        when(bwaDateien.lies(any())).thenReturn(Optional.of(new byte[]{1}));
        when(bwaLeseService.lies(any(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(new BwaLeseService.Kopfdaten(2026, 5));

        assertThat(service.processSteuerberaterEmail(email)).isTrue();

        verify(bwaLeseService).lies(any(), any(), org.mockito.ArgumentMatchers.eq(true));
    }
}
