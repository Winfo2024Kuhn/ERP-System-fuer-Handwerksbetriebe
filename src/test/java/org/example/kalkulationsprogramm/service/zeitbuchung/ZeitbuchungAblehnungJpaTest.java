package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungAuditRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Abgelehnte Änderungen mit echter Transaktionsgrenze (H2): Der Test selbst läuft ohne Transaktion, {@code aendern}
 * öffnet und beendet also seine eigene wie im Betrieb. Danach steht die Buchung unverändert in der Datenbank und der
 * Verlauf ist leer. Weil nichts automatisch zurückrollt, räumt der Test selbst auf.
 */
@DataJpaTest(showSql = false)
@Import({ ZeitbuchungBearbeitung.class, ZeitbuchungAuditService.class })
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ZeitbuchungAblehnungJpaTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 28);
    private static final LocalDateTime BEGINN = HEUTE.atTime(8, 0, 15);
    private static final LocalDateTime ENDE = HEUTE.atTime(9, 0, 30);

    @Autowired ZeitbuchungBearbeitung bearbeitung;
    @Autowired ZeitbuchungRepository buchungen;
    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired ZeitbuchungAuditRepository protokoll;
    @MockitoBean MonatsSaldoService monatsSaldo;

    private Mitarbeiter max;
    private Long id;

    @BeforeEach
    void anlegen() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        max = mitarbeiter.save(m);

        Zeitbuchung b = new Zeitbuchung();
        b.setMitarbeiter(max);
        b.setStartZeit(BEGINN);
        b.setEndeZeit(ENDE);
        b.setNotiz("alt");
        id = buchungen.save(b).getId();
    }

    @AfterEach
    void aufraeumen() {
        protokoll.deleteAll(protokoll.findByZeitbuchungIdOrderByVersionDesc(id));
        buchungen.deleteById(id);
        mitarbeiter.deleteById(max.getId());
    }

    private void verschiebeAuf(LocalDate tag, ZeitkorrekturRecht recht) {
        bearbeitung.aendern(id, Map.of("startZeit", tag + "T08:00:00", "endeZeit", tag + "T09:00:00", "notiz", "neu"),
                "Korrektur", max, recht);
    }

    private void unveraendertUndOhneVerlauf() {
        assertThat(buchungen.findById(id)).get()
                .extracting(Zeitbuchung::getStartZeit, Zeitbuchung::getEndeZeit, Zeitbuchung::getNotiz,
                        Zeitbuchung::getVersion)
                .containsExactly(BEGINN, ENDE, "alt", 1);
        assertThat(protokoll.findByZeitbuchungIdOrderByVersionDesc(id)).isEmpty();
    }

    @Test
    void heutigeBuchungAufGesternAbgelehntUndUnveraendert() {
        assertThatThrownBy(() -> verschiebeAuf(HEUTE.minusDays(1), new ZeitkorrekturRecht(HEUTE, true)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));

        unveraendertUndOhneVerlauf();
    }

    @Test
    void verschiebenInAbgeschlossenenMonatAbgelehntUndUnveraendert() {
        given(monatsSaldo.isMonatFestgeschrieben(max.getId(), 2026, 11)).willReturn(true);

        assertThatThrownBy(() -> verschiebeAuf(LocalDate.of(2026, 11, 30), new ZeitkorrekturRecht(HEUTE, false)))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);

        unveraendertUndOhneVerlauf();
    }

    /**
     * Die echte Monatsprüfung fragt die Datenbank ab. Stünden die neuen Zeiten da schon in der Buchung, schriebe
     * Hibernate sie per Auto-Flush. Die Abfrage hier steht für die echte und darf den neuen Beginn noch nicht finden.
     */
    @Test
    void monatspruefungSchreibtKeinenHalbfertigenStand() {
        LocalDateTime neu = LocalDateTime.of(2026, 11, 30, 8, 0);
        given(monatsSaldo.isMonatFestgeschrieben(max.getId(), 2026, 11)).willAnswer(aufruf -> {
            List<Zeitbuchung> imZielmonat = buchungen.findUeberlappende(max.getId(), neu, neu.plusHours(1));
            assertThat(imZielmonat).isEmpty();
            return true;
        });

        assertThatThrownBy(() -> verschiebeAuf(neu.toLocalDate(), new ZeitkorrekturRecht(HEUTE, false)))
                .isInstanceOf(ZeitbuchungBearbeitung.MonatFestgeschrieben.class);
    }

    /** Gegenprobe: Ohne Ablehnung schreibt derselbe Aufruf Buchung und Verlauf wirklich fest. */
    @Test
    void erlaubteAenderungWirdGespeichert() {
        verschiebeAuf(HEUTE.minusDays(1), new ZeitkorrekturRecht(HEUTE, false));

        assertThat(buchungen.findById(id)).get().extracting(Zeitbuchung::getStartZeit)
                .isEqualTo(HEUTE.minusDays(1).atTime(8, 0));
        assertThat(protokoll.findByZeitbuchungIdOrderByVersionDesc(id)).hasSize(1);
    }
}
