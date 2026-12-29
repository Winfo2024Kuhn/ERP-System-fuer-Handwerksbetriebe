package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.dto.dateistaende.DateiStaendeDto;
import org.example.kalkulationsprogramm.mapper.ProduktkategorieMapper;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.DateiStaendeRepository;
import org.example.kalkulationsprogramm.repository.DateiStandRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.ZugferdExtractorService;
import org.example.kalkulationsprogramm.service.projektpreis.ProjektpreisService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.EntityManager;

/** Datei-Ordner, stellbare Uhr und Helfer für {@link DateiStaendeTestfaelle}; jeder Schritt läuft in eigener Transaktion. */
@Import({ StaendeSperre.class, StaendeAblage.class, Planungsordner.class, PlattenPlatz.class, DateiKopie.class,
        StandSicherung.class, StaendeVerwaltung.class, StandWiederherstellung.class, StaendePruefung.class,
        StaendeAnzeige.class, StandDownload.class, Planungsdokumente.class, DokumentStaende.class,
        StaendeAufraeumung.class, StandDatei.class,
        DateiStaendeUmgebung.StellbareUhr.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
abstract class DateiStaendeUmgebung {

    static final Path UPLOADS = neuerOrdner("staende-uploads");
    static final Path CAD = UPLOADS.resolve("CADdrawings");
    static final Instant GESPEICHERT = Instant.parse("2026-12-29T13:30:00Z");

    /** Uhr, die der Test weiterstellt. */
    static class TestUhr extends Clock {
        private Instant jetzt = Instant.parse("2026-12-29T14:00:00Z");

        void weiter(Duration dauer) {
            jetzt = jetzt.plus(dauer);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("Europe/Berlin");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return jetzt;
        }
    }

    @TestConfiguration
    static class StellbareUhr {
        @Bean
        TestUhr clock() {
            return new TestUhr();
        }
    }

    @Autowired StaendeVerwaltung verwaltung;
    @Autowired StandWiederherstellung wiederherstellung;
    @Autowired StaendePruefung pruefung;
    @Autowired StaendeAufraeumung aufraeumung;
    @Autowired StaendeAnzeige anzeige;
    @Autowired StandDownload download;
    @Autowired DokumentStaende dokumentStaende;
    @Autowired StandSicherung sicherung;
    @Autowired StaendeSperre sperre;
    @Autowired TransactionTemplate transaktion;
    @Autowired DateiStaendeRepository koepfe;
    @Autowired DateiStandRepository staende;
    @Autowired ProjektDokumentRepository dokumente;
    @Autowired AnfrageDokumentRepository anfrageDokumente;
    @Autowired EntityManager em;
    @Autowired TestUhr uhr;
    @MockitoBean SystemSettingsService einstellungen;
    @MockitoSpyBean DateiKopie dateiKopie;
    @MockitoSpyBean PlattenPlatz plattenPlatz;
    @MockitoSpyBean StaendeAblage ablage;
    @Autowired JdbcTemplate jdbc;

    String name;
    Path datei;

    static Path neuerOrdner(String praefix) {
        try {
            Path ordner = Files.createTempDirectory(praefix);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> loesche(ordner)));
            return ordner;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void loesche(Path ordner) {
        try (Stream<Path> alle = Files.walk(ordner)) {
            alle.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignoriert) {
            // Temp-Ordner
        }
    }

    @BeforeEach
    void dateiAnlegen() throws IOException {
        Files.createDirectories(CAD);
        when(einstellungen.getDateiOrdnerPfad()).thenReturn(CAD.toString());
        name = lege("xlsx");
        datei = CAD.resolve(name);
        schreibe("Stand 1", GESPEICHERT);
    }

    String lege(String endung) {
        ProjektDokument dokument = new ProjektDokument();
        dokument.setOriginalDateiname("Kalkulation Müller." + endung);
        dokument.setGespeicherterDateiname(UUID.randomUUID() + "." + endung);
        return dokumente.save(dokument).getGespeicherterDateiname();
    }

    @AfterEach
    void aufraeumen() {
        staende.deleteAll();
        koepfe.deleteAll();
        dokumente.deleteAll(dokumente.findAll().stream()
                .filter(d -> "Kalkulation Müller".equals(d.getOriginalDateiname().split("\\.")[0])).toList());
    }

    void schreibe(String inhalt, Instant geaendert) throws IOException {
        Files.writeString(datei, inhalt);
        Files.setLastModifiedTime(datei, FileTime.from(geaendert));
    }

    /** Ändert die Datei und lässt die Hintergrundprüfung den Stand sichern. */
    void aendereUndSichere(int nummer) throws IOException {
        schreibe("Stand " + nummer, GESPEICHERT.plusSeconds(60L * nummer));
        pruefeNachRuhe();
    }

    void pruefeNachRuhe() {
        pruefung.pruefe();
        uhr.weiter(Duration.ofMinutes(10));
        pruefung.pruefe();
    }

    /** Wartet, bis ein anderer Lauf an einer Sperre der Datenbank hängt; so ist die Reihenfolge im Test sicher. */
    void warteBisJemandAnEinerSperreWartet() {
        String wartende = jdbc.execute((ConnectionCallback<String>) c -> c.getMetaData().getDatabaseProductName())
                .equals("H2") ? "SELECT COUNT(*) FROM INFORMATION_SCHEMA.SESSIONS WHERE BLOCKER_ID IS NOT NULL"
                        : "SELECT COUNT(*) FROM pg_locks WHERE NOT granted";
        long ende = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (jdbc.queryForObject(wartende, Long.class) == 0) {
            assertThat(System.nanoTime()).as("niemand wartet an der Sperre").isLessThan(ende);
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
        }
    }

    DateiStaendeDto dto() {
        return anzeige.zeige(name);
    }

    List<String> inhalte() {
        return dto().staende().stream().map(s -> inhalt(s.id())).toList();
    }

    String inhalt(Long standId) {
        StandDownload.Datei geladen = download.oeffne(name, standId);
        try (var strom = geladen.inhalt()) {
            return new String(strom.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    List<String> dateienInAblage() throws IOException {
        Path ordner = UPLOADS.resolve("staende").resolve(name);
        if (!Files.exists(ordner)) {
            return List.of();
        }
        try (Stream<Path> alle = Files.list(ordner)) {
            return alle.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    static org.assertj.core.api.ThrowableAssert.ThrowingCallable pruefbar(Runnable r) {
        return r::run;
    }

    void erwarteFehler(int status, String teil, Runnable aufruf) {
        assertThatThrownBy(pruefbar(aufruf)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode().value()).isEqualTo(status);
            assertThat(e.getReason()).contains(teil);
        });
    }

    /** Echter Dateidienst auf dem Testordner, alles Übrige ohne Funktion. */
    DateiSpeicherService speicher(AnfrageDokumentRepository anfragen, StaendeVerwaltung staendeVerwaltung) {
        return new DateiSpeicherService(UPLOADS.toString(), UPLOADS.toString(), UPLOADS.toString(),
                UPLOADS.toString(), "", dokumente, mock(ProjektRepository.class), anfragen,
                mock(AnfrageRepository.class), mock(ProduktkategorieRepository.class),
                mock(ZugferdExtractorService.class), mock(ProduktkategorieMapper.class), einstellungen,
                mock(AusgangsGeschaeftsDokumentService.class), mock(ProjektpreisService.class), staendeVerwaltung);
    }
}
