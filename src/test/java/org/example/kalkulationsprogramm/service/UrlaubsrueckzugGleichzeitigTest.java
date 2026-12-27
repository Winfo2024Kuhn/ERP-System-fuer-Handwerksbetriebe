package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.FestgeschriebeneMonate;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.Krankheitsstunden;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.UrlaubBeiKrankheit;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.service.abwesenheit.FesteUhr;
import org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstagZuordnung;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Zwei Admins entscheiden im selben Moment über dieselbe Anfrage: zwei echte Transaktionen, nur die erste wirkt. */
@DataJpaTest(showSql = false)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ UrlaubsrueckzugService.class, UrlaubsantragService.class, AntragSperre.class, KrankheitstagZuordnung.class, WerktageRechner.class, UrlaubBeiKrankheit.class, Krankheitsstunden.class, org.example.kalkulationsprogramm.service.langzeitkrankmeldung.KrankheitstageEintragen.class,
        FestgeschriebeneMonate.class, MonatsSaldoSperre.class, FesteUhr.class })
public class UrlaubsrueckzugGleichzeitigTest {

    @Autowired UrlaubsrueckzugService rueckzuege;
    @Autowired UrlaubsantragRepository antraege;
    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired PlatformTransactionManager transaktionen;
    @MockitoBean FeiertagService feiertage;
    @MockitoBean ZeitkontoService zeitkonto;
    @MockitoBean MonatsSaldoService monatsSaldo;
    @MockitoBean TagesSollService tagesSoll;
    @MockitoBean LangzeitkrankmeldungService langzeit;
    @MockitoBean UrlaubskontoService konto;
    @MockitoBean UrlaubsantragPush push;

    private Mitarbeiter max;
    private Long id;

    @BeforeEach
    void anlegen() {
        max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max = mitarbeiter.save(max);
        Urlaubsantrag a = new Urlaubsantrag();
        a.setMitarbeiter(max);
        a.setStatus(Status.GENEHMIGT);
        a.setVonDatum(LocalDate.of(2026, 12, 28));
        a.setBisDatum(LocalDate.of(2026, 12, 29));
        a.setRueckzugBeantragtAm(LocalDateTime.of(2026, 11, 30, 9, 0));
        id = antraege.save(a).getId();
    }

    /** Hier rollt nichts von selbst zurück. */
    @AfterEach
    void aufraeumen() {
        antraege.deleteById(id);
        mitarbeiter.deleteById(max.getId());
    }

    @Test
    @DisplayName("Der zweite wartet auf den ersten und bekommt dann „kein Zurückziehen beantragt“")
    void nurEinmal() throws Exception {
        CountDownLatch entschieden = new CountDownLatch(1);
        CompletableFuture<Void> erster = CompletableFuture.runAsync(() -> new TransactionTemplate(transaktionen).executeWithoutResult(t -> {
            rueckzuege.genehmigen(id);
            antraege.flush();
            entschieden.countDown();
            warten(500);
        }));
        assertThat(entschieden.await(10, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<Void> zweiter = CompletableFuture.runAsync(() -> rueckzuege.ablehnen(id));

        erster.get(10, TimeUnit.SECONDS);
        assertThatThrownBy(zweiter::join).isInstanceOf(CompletionException.class).cause()
                .isInstanceOf(UngueltigeEingabeException.class).hasMessage("Für diesen Antrag ist kein Zurückziehen beantragt.");
        assertThat(antraege.findById(id)).get().satisfies(a -> {
            assertThat(a.getStatus()).isEqualTo(Status.STORNIERT);
            assertThat(a.getRueckzugErgebnis()).isEqualTo(Urlaubsantrag.RueckzugErgebnis.GENEHMIGT);
        });
    }

    private static void warten(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
