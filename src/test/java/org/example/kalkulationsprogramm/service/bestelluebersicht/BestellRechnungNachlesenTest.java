package org.example.kalkulationsprogramm.service.bestelluebersicht;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.LieferantenArtikelPreise;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto.ImportRequest;
import org.example.kalkulationsprogramm.service.AufteilungsUebernahme;
import org.example.kalkulationsprogramm.service.BelegZuordnungService;
import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentImportService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.LieferantStandardKostenstelleAutoAssigner;
import org.example.kalkulationsprogramm.service.PreisUebernahmeEventListener;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.AnalyseBausteine;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungBelegDateien;
import org.example.kalkulationsprogramm.service.fassung.NummernPruefung;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nach „Rechnung hochladen“ liest die KI im Hintergrund nach: Sie ergänzt Positionen, Preise und weitere
 * Lieferscheine, die geprüften Angaben bleiben. Echte Datenbank, echte Transaktionen; nur KI und Dateiablage sind
 * gemockt. Der Hintergrund läuft wie im Betrieb in einem eigenen Thread, der Test wartet darauf.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ BestellRechnungUpload.class, LieferantDokumentImportService.class, RechnungsVorschlagService.class,
        BelegZuordnungService.class, AnalyseBausteine.class, LieferantDokumentAbgleich.class,
        GespeichertePositionen.class, LieferantDokumentPositionService.class, AufteilungsUebernahme.class,
        LieferantDokumentPositionLeser.class, LieferantDokumentDateiService.class, PreisUebernahmeEventListener.class,
        PreisUebernahmeService.class, BestellRechnungNachlesenTest.Konfiguration.class })
class BestellRechnungNachlesenTest {

    /** Art, Nummer, Datum und Betrag falsch gelesen; dazu ein Lieferschein, den der Nutzer nicht gewählt hat. */
    private static final String KI_ANTWORT = """
            {"dokumentTyp":"LIEFERSCHEIN","dokumentNummer":"RE-9999","dokumentDatum":"2019-01-01","betragNetto":100,
             "betragBrutto":119,"mwstSatz":0.19,"bestellnummer":"BEST-77","aiConfidence":0.4,
             "weitereReferenzen":["LS-2026-4712"],
             "artikelPositionen":[{"externeArtikelnummer":"FL-30-5","bezeichnung":"Flachstahl 30x5","menge":2,
              "mengeneinheit":"Stück","einzelpreis":"7.50","preiseinheit":"1 Stück"}]}
            """;

    @TempDir
    static Path ablage;

    @TestConfiguration
    static class Konfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults().findAndAddModules().build();
        }

        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }

        @Bean(name = "taskExecutor")
        TaskExecutor taskExecutor() {
            return aufgabe -> CompletableFuture.runAsync(aufgabe).join();
        }
    }

    @DynamicPropertySource
    static void ordner(DynamicPropertyRegistry r) {
        r.add("file.supplier-mail-attachment-dir", ablage::toString);
        r.add("file.mail-attachment-dir", ablage::toString);
    }

    @Autowired private BestellRechnungUpload upload;
    @Autowired private PlatformTransactionManager transaktionen;
    @Autowired private EntityManager em;
    @MockitoBean private KiDienst kiDienst;
    @MockitoBean private ZugferdExtractorService zugferd;
    @MockitoBean private ERechnungBelegDateien belegDateien;
    @MockitoBean private LieferantStandardKostenstelleAutoAssigner kostenstelle;
    @MockitoBean private BankverbindungNachBelegSpeichern bankverbindung;
    @MockitoBean private BankverbindungAbgleich bankverbindungen;
    @MockitoBean private NummernPruefung nummern;

    private TransactionTemplate tx;
    private Long lieferantId;
    private Long gewaehlt;
    private Long weiterer;

    @BeforeEach
    void richteEin() {
        tx = new TransactionTemplate(transaktionen);
        when(zugferd.extract(any(), any())).thenReturn(new org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten());
        when(kiDienst.verfuegbar(any())).thenReturn(true);
        tx.executeWithoutResult(s -> {
            var lieferant = new Lieferanten();
            lieferant.setLieferantenname("Muster Stahl GmbH " + UUID.randomUUID());
            em.persist(lieferant);
            lieferantId = lieferant.getId();
            var artikel = new Artikel();
            artikel.setProduktname("Flachstahl 30x5");
            artikel.setVerrechnungseinheit(Verrechnungseinheit.STUECK);
            em.persist(artikel);
            var preis = new LieferantenArtikelPreise();
            preis.setLieferant(lieferant);
            preis.setArtikel(artikel);
            preis.setExterneArtikelnummer("FL-30-5");
            preis.setPreis(new BigDecimal("6.00"));
            preis.setPreisAenderungsdatum(tag(LocalDate.of(2026, 1, 1)));
            em.persist(preis);
            gewaehlt = lieferschein(lieferant, "LS-2026-4711").getId();
            weiterer = lieferschein(lieferant, "LS-2026-4712").getId();
        });
    }

    @Test
    @DisplayName("KI ergänzt Positionen, Preise und den zweiten Lieferschein, Kopfdaten und Art bleiben")
    void ergaenztOhneGeprueftesZuAendern() throws Exception {
        when(kiDienst.sende(any(), any(), any()))
                .thenReturn(new KiErgebnis(KI_ANTWORT, false, KiAnbieterTyp.GEMINI, "test-modell"));

        Long id = hochladen();

        pruefeKopfdaten(id);
        tx.executeWithoutResult(s -> {
            assertThat(em.find(LieferantGeschaeftsdokument.class, id).getAiRawJson()).contains("weitereReferenzen");
            assertThat(em.createQuery("SELECT p.bezeichnung FROM LieferantDokumentPosition p"
                    + " WHERE p.geschaeftsdokument.id = :id", String.class).setParameter("id", id).getResultList())
                    .containsExactly("Flachstahl 30x5");
            assertThat(vorgaenger(id)).containsExactlyInAnyOrder(gewaehlt, weiterer);
            LieferantenArtikelPreise preis = aktuellerPreis();
            assertThat(preis.getPreis()).isEqualByComparingTo("7.50");
            // Datum und Nummer, die der Mensch geprüft hat, nicht die falsch gelesenen von 2019
            assertThat(preis.getNotiz()).isEqualTo("Beleg RE-2026-0191");
            assertThat(preis.getPreisAenderungsdatum().getTime()).isEqualTo(tag(LocalDate.of(2026, 12, 5)).getTime());
        });
    }

    @Test
    @DisplayName("Ohne KI oder bei einem Fehler bleibt die gespeicherte Rechnung, wie sie ist")
    void ohneKiWirdNichtsSchlechter() throws Exception {
        when(kiDienst.verfuegbar(any())).thenReturn(false);
        pruefeOhneErgaenzung(hochladen());

        when(kiDienst.verfuegbar(any())).thenReturn(true);
        when(kiDienst.sende(any(), any(), any())).thenThrow(new IllegalStateException("KI nicht erreichbar"));
        pruefeOhneErgaenzung(hochladen());

        org.mockito.Mockito.reset(kiDienst);
        when(kiDienst.verfuegbar(any())).thenReturn(true);
        when(kiDienst.sende(any(), any(), any()))
                .thenReturn(new KiErgebnis("kein JSON", false, KiAnbieterTyp.GEMINI, "test-modell"));
        pruefeOhneErgaenzung(hochladen());
    }

    private void pruefeOhneErgaenzung(Long id) {
        pruefeKopfdaten(id);
        tx.executeWithoutResult(s -> {
            assertThat(em.find(LieferantGeschaeftsdokument.class, id).getAiRawJson()).isNull();
            assertThat(vorgaenger(id)).containsExactly(gewaehlt);
            assertThat(aktuellerPreis().getPreis()).isEqualByComparingTo("6.00");
        });
    }

    private void pruefeKopfdaten(Long id) {
        tx.executeWithoutResult(s -> {
            assertThat(em.find(LieferantDokument.class, id).getTyp()).isEqualTo(LieferantDokumentTyp.RECHNUNG);
            var daten = em.find(LieferantGeschaeftsdokument.class, id);
            assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0191");
            assertThat(daten.getDokumentDatum()).isEqualTo(LocalDate.of(2026, 12, 5));
            assertThat(daten.getBetragBrutto()).isEqualByComparingTo("191.00");
            assertThat(daten.getBetragNetto()).isNull();
            assertThat(daten.getBestellnummer()).isNull();
            assertThat(daten.getDatenquelle()).isNull();
            assertThat(daten.getManuellePruefungErforderlich()).isFalse();
            assertThat(daten.getAiConfidence()).isEqualTo(1.0);
            assertThat(daten.istVonHandGeprueft()).isTrue();
        });
    }

    private Long hochladen() throws Exception {
        Path ordner = Files.createDirectories(ablage.resolve(lieferantId.toString()));
        Files.write(ordner.resolve("uuid.pdf"), "%PDF-1.7".getBytes());
        Files.write(ablage.resolve("uuid.pdf"), "%PDF-1.7".getBytes());
        when(belegDateien.speichereUpload(any(), any())).thenReturn(
                new ERechnungBelegDateien.Upload("Rechnung.pdf", "uuid.pdf", null, false, null, null));
        var angaben = new ImportRequest();
        angaben.setDokumentNummer("RE-2026-0191");
        angaben.setDokumentDatum(LocalDate.of(2026, 12, 5));
        angaben.setBetragBrutto(new BigDecimal("191.00"));
        return upload.speichere(gewaehlt, new MockMultipartFile("datei", "Rechnung.pdf", "application/pdf",
                "%PDF-1.7".getBytes()), angaben, null).id;
    }

    private List<Long> vorgaenger(Long id) {
        return em.find(LieferantDokument.class, id).getVerknuepfteDokumente().stream().map(LieferantDokument::getId)
                .toList();
    }

    private LieferantenArtikelPreise aktuellerPreis() {
        return em.createQuery("SELECT p FROM LieferantenArtikelPreise p WHERE p.lieferant.id = :id AND p.aktuell = true",
                LieferantenArtikelPreise.class).setParameter("id", lieferantId).getSingleResult();
    }

    private LieferantDokument lieferschein(Lieferanten lieferant, String nummer) {
        var dokument = new LieferantDokument();
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        dokument.setUploadDatum(LocalDateTime.of(2026, 12, 1, 8, 0));
        em.persist(dokument);
        var daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(nummer);
        daten.setDokumentDatum(LocalDate.of(2026, 12, 1));
        em.persist(daten);
        return dokument;
    }

    private static Date tag(LocalDate datum) {
        return Date.from(datum.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
