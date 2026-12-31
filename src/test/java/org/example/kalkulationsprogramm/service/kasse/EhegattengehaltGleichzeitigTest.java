package org.example.kalkulationsprogramm.service.kasse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.KasseEinstellung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.dto.EhegattengehaltDto.Uebergabe;
import org.example.kalkulationsprogramm.mapper.BelegMapper;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.EhegattengehaltZahlungRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegPdfService;
import org.example.kalkulationsprogramm.service.KasseSaldoService;
import org.example.kalkulationsprogramm.service.KassenbuchSchreibschutz;
import org.example.kalkulationsprogramm.service.KassenbuchungService;
import org.example.kalkulationsprogramm.service.beleg.BarausgabeKosten;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Zwei drücken im selben Moment „Geld übergeben“: Der zweite wartet auf die gesperrte Einstellungszeile und bekommt
 * dann „schon erledigt“. Zwei echte Transaktionen, Dummy-Person Erika Musterfrau.
 */
@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({EhegattengehaltAuszahlung.class, EhegattengehaltFaelligkeit.class, EhegattengehaltKonfiguration.class,
        KassenbuchungService.class, KasseSaldoService.class, KassenbuchSchreibschutz.class,
        EhegattengehaltGleichzeitigTest.Uhr.class})
class EhegattengehaltGleichzeitigTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 30);
    private static final String GEBUCHT = "gebucht";

    @TestConfiguration
    static class Uhr {
        @Bean
        Clock clock() {
            ZoneId zone = ZoneId.of("Europe/Berlin");
            return Clock.fixed(HEUTE.atTime(9, 0).atZone(zone).toInstant(), zone);
        }
    }

    @Autowired private EhegattengehaltAuszahlung auszahlung;
    @Autowired private EhegattengehaltZahlungRepository zahlungen;
    @Autowired private BelegRepository belege;
    @Autowired private EntityManager em;
    @Autowired private PlatformTransactionManager transaktionen;
    @MockitoBean private MitarbeiterMonatslohn monatslohn;
    @MockitoBean private LohnquittungAnhang lohnquittung;
    @MockitoBean private BelegAuditService auditService;
    @MockitoBean private BelegPdfService belegPdfService;
    @MockitoBean private BelegMapper mapper;
    @MockitoBean private BarausgabeKosten barausgabeKosten;
    @MockitoBean private AusgangsGeschaeftsDokumentService ausgangsrechnungen;

    private TransactionTemplate tx;
    private List<Object> angelegt;

    @BeforeEach
    void einrichten() {
        tx = new TransactionTemplate(transaktionen);
        when(monatslohn.fuer(any(), any())).thenReturn(Optional.of(new BigDecimal("603.00")));
        tx.executeWithoutResult(s -> {
            Sachkonto lohn = new Sachkonto();
            lohn.setNummer("4120");
            lohn.setBezeichnung("Löhne und Gehälter");
            lohn.setKontoTyp(SachkontoTyp.AUFWAND);
            Mitarbeiter erika = new Mitarbeiter();
            erika.setVorname("Erika");
            erika.setNachname("Musterfrau");
            KasseEinstellung einstellung = new KasseEinstellung();
            einstellung.setMindestbestand(new BigDecimal("50.00"));
            einstellung.setEhegattengehaltAktiv(true);
            einstellung.setEhegattengehaltTag(28);
            einstellung.setEhegattengehaltMitarbeiter(erika);
            einstellung.setEhegattengehaltErinnerungAb("2026-12");
            Beleg bestand = new Beleg();
            bestand.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
            bestand.setStatus(BelegStatus.VALIDIERT);
            bestand.setBetragBrutto(new BigDecimal("5000.00"));
            bestand.setBelegDatum(LocalDate.of(2026, 12, 1));
            bestand.setUploadDatum(LocalDate.of(2026, 12, 1).atTime(8, 0));
            angelegt = List.of(lohn, erika, einstellung);
            angelegt.forEach(em::persist);
            em.persist(bestand);
        });
    }

    @AfterEach
    void aufraeumen() {
        tx.executeWithoutResult(s -> {
            zahlungen.deleteAll();
            belege.deleteAll();
            em.flush();
            angelegt.reversed().forEach(e -> em.remove(em.merge(e)));
        });
    }

    @Test
    void zweiGleichzeitig_nurEinerBucht() throws Exception {
        CountDownLatch beideBereit = new CountDownLatch(2);

        List<CompletableFuture<Object>> laeufe = Stream.generate(() -> CompletableFuture.supplyAsync(
                () -> uebergib(beideBereit))).limit(2).toList();
        List<Object> ergebnisse = List.of(laeufe.get(0).get(20, TimeUnit.SECONDS),
                laeufe.get(1).get(20, TimeUnit.SECONDS));

        assertThat(ergebnisse).containsExactlyInAnyOrder(GEBUCHT, HttpStatus.CONFLICT);
        assertThat(zahlungen.count()).isEqualTo(1);
        assertThat(belege.findAll()).filteredOn(b -> b.getBelegKategorie() == BelegKategorie.KASSE_AUSGABE).hasSize(1);
    }

    private Object uebergib(CountDownLatch beideBereit) {
        try {
            beideBereit.countDown();
            beideBereit.await(5, TimeUnit.SECONDS);
            auszahlung.uebergib(new Uebergabe("2026-12", HEUTE, null), null);
            return GEBUCHT;
        } catch (ResponseStatusException e) {
            return e.getStatusCode();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
