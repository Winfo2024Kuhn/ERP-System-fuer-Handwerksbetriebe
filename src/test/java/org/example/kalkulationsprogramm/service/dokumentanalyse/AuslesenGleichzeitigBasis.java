package org.example.kalkulationsprogramm.service.dokumentanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.controller.LieferantDokumentController;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantGeschaeftsdatenAenderung;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdDaten;
import org.example.kalkulationsprogramm.service.AufteilungsUebernahme;
import org.example.kalkulationsprogramm.service.DatensatzLockService;
import org.example.kalkulationsprogramm.service.DokumentAnalyseService;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.GespeichertePositionen;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionLeser;
import org.example.kalkulationsprogramm.service.LieferantDokumentPositionService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.ki.KiAnbieterTyp;
import org.example.kalkulationsprogramm.service.ki.KiDienst;
import org.example.kalkulationsprogramm.service.ki.KiErgebnis;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungAbgleich;
import org.example.kalkulationsprogramm.service.offeneposten.FreigegebeneRechnungSperre;
import org.example.kalkulationsprogramm.service.wareneingang.WareneingangSchutz;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Das Büro speichert 191 €, während das Auslesen derselben Rechnung noch läuft und 119 € liest. Zwei echte
 * Transaktionen auf einer echten Datenbank: In jeder Reihenfolge bleibt stehen, was der Mensch gespeichert hat.
 */
public abstract class AuslesenGleichzeitigBasis {

    private static final String KI_ANTWORT = """
            {"dokumentTyp":"LIEFERSCHEIN","dokumentNummer":"RE-1190","dokumentDatum":"2026-01-01","betragNetto":100,
             "betragBrutto":119,"mwstSatz":0.19,"bestellnummer":"BEST-KI","aiConfidence":0.9,"referenzNummer":"LS-2026-4711",
             "artikelPositionen":[{"bezeichnung":"Flachstahl 30x5","menge":2,"mengeneinheit":"Stk"}]}
            """;
    private static final int WARTEN_SEKUNDEN = 15;
    /** So lange hat die Gegenseite Zeit, in die Sperre zu laufen. */
    private static final int VORSPRUNG_MS = 400;

    @TestConfiguration
    @Import({ AnalyseBausteine.class, LieferantDokumentAbgleich.class, GespeichertePositionen.class,
            LieferantDokumentPositionService.class, AufteilungsUebernahme.class, LieferantDokumentPositionLeser.class,
            LieferantDokumentDateiService.class, LieferantDokumentController.class })
    public static class Bausteine {
        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builderWithJackson2Defaults().findAndAddModules().build();
        }

        @Bean
        Clock clock() {
            return Clock.systemDefaultZone();
        }
    }

    @Autowired private DokumentAnalyseService analyse;
    @Autowired private LieferantDokumentController controller;
    @Autowired private PlatformTransactionManager transaktionen;
    @Autowired private EntityManager em;
    @MockitoBean private KiDienst kiDienst;
    @MockitoBean private ZugferdExtractorService zugferd;
    @MockitoBean private BankverbindungAbgleich bankverbindungen;
    @MockitoBean private LieferantDokumentService dokumentService;
    @MockitoBean private LieferantDokumentZugriffService zugriff;
    @MockitoBean private EmailAttachmentProcessingService emailAnhaenge;
    @MockitoBean private DatensatzLockService bearbeitungsSperre;
    @MockitoBean private FreigegebeneRechnungSperre freigabe;
    @MockitoBean private WareneingangSchutz wareneingang;

    @TempDir
    Path ordner;

    private TransactionTemplate tx;
    private CompletableFuture<Void> buero;
    private final List<Long> angelegt = new ArrayList<>();

    @BeforeEach
    void richteEin() {
        tx = new TransactionTemplate(transaktionen);
        buero = null;
        when(zugferd.extract(any(), any())).thenReturn(new ZugferdDaten());
        when(kiDienst.verfuegbar(any())).thenReturn(true);
        waehrendDieKiLiest(() -> { });
        when(bearbeitungsSperre.isHeldBy(any(), anyLong(), anyLong())).thenReturn(true);
        when(zugriff.sichtbareTypen(any(), any()))
                .thenReturn(Optional.of(EnumSet.allOf(LieferantDokumentTyp.class)));
    }

    /** Die PostgreSQL-Datenbank teilen sich mehrere Testklassen. */
    @AfterEach
    void raeumeAuf() {
        tx.executeWithoutResult(s -> {
            Set<Lieferanten> lieferanten = new HashSet<>();
            angelegt.forEach(id -> em.find(LieferantDokument.class, id).getVerknuepfteDokumente().clear());
            em.flush();
            angelegt.forEach(id -> {
                em.createQuery("DELETE FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :id")
                        .setParameter("id", id).executeUpdate();
                LieferantDokument dokument = em.find(LieferantDokument.class, id);
                lieferanten.add(dokument.getLieferant());
                em.remove(dokument);
            });
            lieferanten.forEach(em::remove);
        });
    }

    @Test
    @DisplayName("Büro speichert, während die KI liest")
    void bueroSpeichertWaehrendDieKiLiest() throws Exception {
        Long id = rechnung(true);
        waehrendDieKiLiest(() -> warte(starteBuero(id)));

        lies(id, "rechnung.png");

        pruefeVonHand(id);
        assertThat(positionen(id)).as("ergänzt wird weiter").isEqualTo(1);
    }

    @Test
    @DisplayName("Geschäftsdaten entstehen erst von Hand, während die KI liest")
    void geschaeftsdatenEntstehenWaehrendDieKiLiest() throws Exception {
        Long id = rechnung(false);
        waehrendDieKiLiest(() -> warte(starteBuero(id)));

        lies(id, "rechnung.png");

        pruefeVonHand(id);
        assertThat(positionen(id)).isEqualTo(1);
    }

    @Test
    @DisplayName("Büro speichert, während die E-Rechnung gelesen wird")
    void bueroSpeichertWaehrendDieERechnungGelesenWird() throws Exception {
        Long id = rechnung(true);
        when(zugferd.extract(any(), any())).thenAnswer(a -> {
            warte(starteBuero(id));
            return eRechnung();
        });

        lies(id, "rechnung.pdf");

        pruefeVonHand(id);
    }

    @Test
    @DisplayName("Das Auslesen ist fertig, während das Büro gerade speichert: Es wartet und ändert nichts")
    void auslesenWartetAufDasBuero() throws Exception {
        for (boolean mitDaten : new boolean[] { true, false }) {
            Long id = rechnung(mitDaten);
            CountDownLatch bueroSchreibt = new CountDownLatch(1);
            doAnswer(a -> {
                em.flush();
                bueroSchreibt.countDown();
                schlafe();
                return null;
            }).when(freigabe).pruefeAenderung(any(), any(), any(), any());
            waehrendDieKiLiest(() -> {
                starteBuero(id);
                warte(bueroSchreibt);
            });

            lies(id, "rechnung.png");

            warte(buero);
            pruefeVonHand(id);
        }
    }

    @Test
    @DisplayName("Das Büro speichert, während das Auslesen gerade schreibt: Es wartet, danach gilt seine Eingabe")
    void bueroWartetAufDasAuslesen() throws Exception {
        for (boolean mitDaten : new boolean[] { true, false }) {
            Long id = rechnung(mitDaten);
            doAnswer(a -> {
                starteBuero(id);
                schlafe();
                return null;
            }).when(bankverbindungen).gleicheAb(any(), any(), any());

            lies(id, "rechnung.png");

            warte(buero);
            pruefeVonHand(id);
        }
    }

    @Test
    @DisplayName("Ohne Eingriff von Hand gilt weiter, was gelesen wurde")
    void ohneEingriffGiltDasGelesene() throws Exception {
        for (boolean mitDaten : new boolean[] { true, false }) {
            Long id = rechnung(mitDaten);

            lies(id, "rechnung.png");

            LieferantGeschaeftsdokument daten = daten(id);
            assertThat(daten.getDokumentNummer()).isEqualTo("RE-1190");
            assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119");
            assertThat(daten.istVonHandGeprueft()).isFalse();
            assertThat(art(id)).isEqualTo(mitDaten ? LieferantDokumentTyp.RECHNUNG : LieferantDokumentTyp.LIEFERSCHEIN);
        }
    }

    /** Rechnung und Lieferschein nennen einander; beide Seiten hängen dieselbe Verbindung an, jede hält ihren Beleg. */
    @Test
    @DisplayName("Auslesen und Büro verknüpfen gleichzeitig dieselben zwei Belege: kein Deadlock")
    void gegenseitigesVerknuepfenOhneDeadlock() throws Exception {
        Long rechnung = rechnung(true);
        Long lieferschein = lieferscheinZu(rechnung);
        CyclicBarrier beideHaltenIhrenBeleg = new CyclicBarrier(2);
        doAnswer(a -> beideHaltenIhrenBeleg.await(WARTEN_SEKUNDEN, TimeUnit.SECONDS))
                .when(bankverbindungen).gleicheAb(any(), any(), any());
        doAnswer(a -> beideHaltenIhrenBeleg.await(WARTEN_SEKUNDEN, TimeUnit.SECONDS))
                .doNothing().when(freigabe).pruefeAenderung(any(), any(), any(), any());
        waehrendDieKiLiest(() -> starteBuero(lieferschein, lieferscheinEingabe()));

        lies(rechnung, "rechnung.png");

        // Beide hängen die Verbindung an die Rechnung: Der Zweite darf „inzwischen geändert“ melden, nie ein Deadlock
        Throwable fehler = catchThrowable(() -> warte(buero));
        if (fehler != null) {
            assertThat(fehler).hasCauseInstanceOf(ObjectOptimisticLockingFailureException.class);
            warte(starteBuero(lieferschein, lieferscheinEingabe()));
        }
        assertThat(daten(lieferschein).getDokumentDatum()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(vorgaenger(rechnung)).containsExactly(lieferschein);
    }

    @Test
    @DisplayName("Auslesen hält den Beleg zu lange: 409 mit Meldung, mit und ohne Geschäftsdaten")
    void bueroWartetNichtEndlos() throws Exception {
        for (boolean mitDaten : new boolean[] { true, false }) {
            Long id = rechnung(mitDaten);
            AtomicReference<Throwable> fehler = new AtomicReference<>();
            doAnswer(a -> {
                fehler.set(catchThrowable(() -> warte(starteBuero(id))));
                return null;
            }).when(bankverbindungen).gleicheAb(any(), any(), any());

            lies(id, "rechnung.png");

            assertThat(fehler.get()).as("mit Geschäftsdaten: " + mitDaten)
                    .hasCauseInstanceOf(ResponseStatusException.class);
            var antwort = (ResponseStatusException) fehler.get().getCause();
            assertThat(antwort.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(antwort.getReason()).startsWith("Das Dokument wird gerade ausgelesen.");
        }
    }

    private Long lieferscheinZu(Long rechnung) {
        return tx.execute(s -> {
            var verweis = em.find(LieferantGeschaeftsdokument.class, rechnung);
            verweis.setDokumentNummer("RE-1190");
            verweis.setReferenzNummer("LS-2026-4711");
            var dokument = new LieferantDokument();
            dokument.setLieferant(verweis.getDokument().getLieferant());
            dokument.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
            dokument.setUploadDatum(LocalDateTime.of(2026, 12, 1, 8, 0));
            em.persist(dokument);
            var daten = new LieferantGeschaeftsdokument();
            daten.setDokument(dokument);
            daten.setDokumentNummer("LS-2026-4711");
            em.persist(daten);
            angelegt.add(dokument.getId());
            return dokument.getId();
        });
    }

    private static LieferantDokumentController.UpdateDokumentRequest lieferscheinEingabe() {
        var eingabe = new LieferantDokumentController.UpdateDokumentRequest();
        eingabe.geschaeftsdaten = new LieferantGeschaeftsdatenAenderung();
        eingabe.geschaeftsdaten.dokumentNummer = "LS-2026-4711";
        eingabe.geschaeftsdaten.dokumentDatum = "2026-11-30";
        return eingabe;
    }

    private List<Long> vorgaenger(Long id) {
        return tx.execute(s -> em.find(LieferantDokument.class, id).getVerknuepfteDokumente().stream()
                .map(LieferantDokument::getId).toList());
    }

    private void lies(Long id, String dateiname) throws Exception {
        Path datei = Files.write(ordner.resolve(UUID.randomUUID() + dateiname), new byte[] { 1, 2, 3 });
        tx.executeWithoutResult(s -> em.find(LieferantDokument.class, id).setOriginalDateiname(dateiname));
        LieferantDokument verweis = new LieferantDokument();
        verweis.setId(id);
        assertThat(analyse.analysiereDokument(verweis, datei)).as("Auslesen gelungen").isNotNull();
    }

    private void waehrendDieKiLiest(Runnable aktion) {
        // doAnswer: when(...) würde die vorige Aktion noch einmal auslösen
        doAnswer(a -> {
            aktion.run();
            return new KiErgebnis(KI_ANTWORT, false, KiAnbieterTyp.GEMINI, "test-modell");
        }).when(kiDienst).sende(any(), any(), any());
    }

    /** Das Büro speichert im Bearbeiten-Fenster 191 € und die Art „Rechnung“, in eigenem Thread und eigener Transaktion. */
    private CompletableFuture<Void> starteBuero(Long id) {
        var eingabe = new LieferantDokumentController.UpdateDokumentRequest();
        eingabe.typ = "RECHNUNG";
        eingabe.geschaeftsdaten = new LieferantGeschaeftsdatenAenderung();
        eingabe.geschaeftsdaten.dokumentNummer = "RE-2026-0191";
        eingabe.geschaeftsdaten.betragBrutto = 191.0;
        return starteBuero(id, eingabe);
    }

    private CompletableFuture<Void> starteBuero(Long id, LieferantDokumentController.UpdateDokumentRequest eingabe) {
        buero = CompletableFuture.runAsync(() -> tx.executeWithoutResult(s -> {
            var person = new FrontendUserPrincipal(1L, "max", "Max Mustermann", "x", true, Set.of());
            controller.updateDokument(id, eingabe,
                    new UsernamePasswordAuthenticationToken(person, null, person.getAuthorities()));
        }));
        return buero;
    }

    /** Schon einmal mit 119 € als Rechnung ausgelesen, oder erst hochgeladen und die Art noch offen. */
    private Long rechnung(boolean mitDaten) {
        return tx.execute(s -> {
            var lieferant = new Lieferanten();
            lieferant.setLieferantenname("Muster Stahl GmbH " + UUID.randomUUID());
            em.persist(lieferant);
            var dokument = new LieferantDokument();
            dokument.setLieferant(lieferant);
            dokument.setTyp(mitDaten ? LieferantDokumentTyp.RECHNUNG : LieferantDokumentTyp.SONSTIG);
            dokument.setUploadDatum(LocalDateTime.of(2026, 12, 1, 8, 0));
            em.persist(dokument);
            if (mitDaten) {
                var daten = new LieferantGeschaeftsdokument();
                daten.setDokument(dokument);
                daten.setBetragBrutto(new BigDecimal("119.00"));
                daten.setDatenquelle("AI");
                em.persist(daten);
            }
            angelegt.add(dokument.getId());
            return dokument.getId();
        });
    }

    private void pruefeVonHand(Long id) {
        LieferantGeschaeftsdokument daten = daten(id);
        assertThat(daten.istVonHandGeprueft()).isTrue();
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("191");
        assertThat(daten.getDokumentNummer()).isEqualTo("RE-2026-0191");
        assertThat(art(id)).isEqualTo(LieferantDokumentTyp.RECHNUNG);
    }

    private LieferantGeschaeftsdokument daten(Long id) {
        return tx.execute(s -> em.find(LieferantGeschaeftsdokument.class, id));
    }

    private LieferantDokumentTyp art(Long id) {
        return tx.execute(s -> em.find(LieferantDokument.class, id).getTyp());
    }

    private long positionen(Long id) {
        return tx.execute(s -> em.createQuery(
                "SELECT COUNT(p) FROM LieferantDokumentPosition p WHERE p.geschaeftsdokument.id = :id", Long.class)
                .setParameter("id", id).getSingleResult());
    }

    private static ZugferdDaten eRechnung() {
        ZugferdDaten daten = new ZugferdDaten();
        daten.setRechnungsnummer("RE-XML");
        daten.setBetrag(new BigDecimal("119.00"));
        daten.setGeschaeftsdokumentart("Gutschrift");
        return daten;
    }

    private static void warte(CompletableFuture<Void> lauf) {
        lauf.orTimeout(WARTEN_SEKUNDEN, TimeUnit.SECONDS).join();
    }

    private static void warte(CountDownLatch zeichen) {
        try {
            assertThat(zeichen.await(WARTEN_SEKUNDEN, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void schlafe() {
        try {
            Thread.sleep(VORSPRUNG_MS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
