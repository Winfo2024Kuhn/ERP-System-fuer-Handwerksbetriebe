package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitbuchungAudit;
import org.example.kalkulationsprogramm.repository.ZeitbuchungAuditRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.ZeitbuchungAuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Mini-Überlappungen beim Speichern am PC mit echter Datenbank (H2): Die Nachbar-Abfrage darf über Hibernates
 * Auto-Flush keinen halbfertigen Stand schreiben, der Nachbar bleibt unverändert, das Protokoll trägt die
 * gespeicherten Zeiten.
 */
@DataJpaTest(showSql = false)
@Import({ ZeitbuchungBearbeitung.class, ZeitbuchungAuditService.class })
class ZeitbuchungAnschlussJpaTest {

    private static final ZeitkorrekturRecht OHNE_TAGESGRENZE =
            new ZeitkorrekturRecht(LocalDate.of(2026, 9, 1), false);

    @Autowired TestEntityManager em;
    @Autowired ZeitbuchungBearbeitung bearbeitung;
    @Autowired ZeitbuchungAuditRepository protokoll;
    @MockitoBean MonatsSaldoService monatsSaldo;

    private Mitarbeiter max;

    @BeforeEach
    void anlegen() {
        max = mitarbeiter("Max");
    }

    private Mitarbeiter mitarbeiter(String vorname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        return em.persist(m);
    }

    private static LocalDateTime um(String zeit) {
        return LocalDateTime.parse("2026-09-01T" + zeit);
    }

    private Long buchung(Mitarbeiter m, String start, String ende) {
        Zeitbuchung b = new Zeitbuchung();
        b.setMitarbeiter(m);
        b.setStartZeit(um(start));
        b.setEndeZeit(ende == null ? null : um(ende));
        return em.persistAndFlush(b).getId();
    }

    private Zeitbuchung aendere(Long id, Map<String, Object> data) {
        em.clear();
        bearbeitung.aendern(id, data, "Korrektur", em.find(Mitarbeiter.class, max.getId()), OHNE_TAGESGRENZE);
        return neuGeladen(id);
    }

    private Zeitbuchung neuGeladen(Long id) {
        em.flush();
        em.clear();
        return em.find(Zeitbuchung.class, id);
    }

    @Test
    void aendernSchliesstDieLueckeUndLaesstDenNachbarnUnveraendert() {
        Long a = buchung(max, "07:00:00", "16:43:55");
        Long b = buchung(max, "16:43:55", "17:30:00");

        Zeitbuchung gespeichert = aendere(b, Map.of("startZeit", "2026-09-01T16:43:00", "notiz", "Nachtrag"));

        assertThat(gespeichert.getStartZeit()).isEqualTo(um("16:43:55"));
        assertThat(gespeichert.getEndeZeit()).isEqualTo(um("17:30:00"));
        Zeitbuchung nachbar = em.find(Zeitbuchung.class, a);
        assertThat(nachbar.getEndeZeit()).isEqualTo(um("16:43:55"));
        assertThat(nachbar.getVersion()).isEqualTo(1);
        assertThat(protokoll.findByZeitbuchungIdOrderByVersionDesc(b)).singleElement()
                .extracting(ZeitbuchungAudit::getVersion, ZeitbuchungAudit::getStartZeit)
                .containsExactly(2, um("16:43:55"));
        assertThat(protokoll.findByZeitbuchungIdOrderByVersionDesc(a)).isEmpty();
    }

    /**
     * Um 16:43:00 beginnt schon eine andere Buchung. Stünde der eingegebene Beginn vor der Nachbar-Abfrage in der
     * Entity, schriebe Hibernate ihn per Auto-Flush und verletzte die eindeutigen Startzeiten.
     */
    @Test
    void nachbarAbfrageSchreibtKeinenHalbfertigenStand() {
        buchung(max, "07:00:00", "16:43:20");
        buchung(max, "16:43:00", "16:43:10");
        Long b = buchung(max, "16:50:00", "17:30:00");

        Zeitbuchung gespeichert = aendere(b, Map.of("startZeit", "2026-09-01T16:43:00"));

        assertThat(gespeichert.getStartZeit()).isEqualTo(um("16:43:20"));
    }

    @Test
    void nachtragenPasstBeideEndenAn() {
        buchung(max, "07:00:00", "12:00:40");
        buchung(max, "12:29:15", null);
        Map<String, Object> pause = new HashMap<>();
        pause.put("mitarbeiterId", max.getId());
        pause.put("projektId", -1);
        pause.put("typ", "PAUSE");
        pause.put("startZeit", "2026-09-01T12:00:00");
        pause.put("endeZeit", "2026-09-01T12:30:00");

        Zeitbuchung gespeichert = neuGeladen(bearbeitung.nachtragen(pause, max, OHNE_TAGESGRENZE).getId());

        assertThat(gespeichert.getStartZeit()).isEqualTo(um("12:00:40"));
        assertThat(gespeichert.getEndeZeit()).isEqualTo(um("12:29:15"));
        // 28 volle Minuten statt 30
        assertThat(gespeichert.getAnzahlInStunden()).isEqualByComparingTo(new BigDecimal("0.47"));
    }

    /** Antwort verloren, noch einmal gesendet: Der zweite Eintrag landet auf demselben Beginn und wird abgelehnt. */
    @Test
    void zweimalDasselbeNachtragenWirdAbgelehnt() {
        buchung(max, "07:00:00", "16:43:55");
        Map<String, Object> pause = Map.of("mitarbeiterId", max.getId(), "projektId", -1, "typ", "PAUSE",
                "startZeit", "2026-09-01T16:43:00", "endeZeit", "2026-09-01T17:30:00");
        assertThat(bearbeitung.nachtragen(pause, max, OHNE_TAGESGRENZE).getStartZeit()).isEqualTo(um("16:43:55"));

        assertThatThrownBy(() -> bearbeitung.nachtragen(pause, max, OHNE_TAGESGRENZE))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("UK_ZEITBUCHUNG_MITARBEITER_START");
    }

    @Test
    void buchungenAndererMitarbeiterZaehlenNicht() {
        buchung(mitarbeiter("Moritz"), "07:00:00", "16:43:55");
        Long b = buchung(max, "16:45:00", "17:30:00");

        assertThat(aendere(b, Map.of("startZeit", "2026-09-01T16:43:00")).getStartZeit()).isEqualTo(um("16:43:00"));
    }

    @Test
    void eigeneGespeicherteZeitZaehltNichtAlsNachbar() {
        // Alter Stand 16:00:00–16:43:30; er darf den neuen Beginn 16:43:00 nicht auf 16:43:30 ziehen.
        Long b = buchung(max, "16:00:00", "16:43:30");

        Zeitbuchung gespeichert = aendere(b,
                Map.of("startZeit", "2026-09-01T16:43:00", "endeZeit", "2026-09-01T17:30:00"));

        assertThat(gespeichert.getStartZeit()).isEqualTo(um("16:43:00"));
    }

    @Test
    void ueberlappungAbEinerMinuteBleibtWieEingegeben() {
        buchung(max, "07:00:00", "16:44:00");
        Long b = buchung(max, "16:45:00", "17:30:00");

        assertThat(aendere(b, Map.of("startZeit", "2026-09-01T16:43:00")).getStartZeit()).isEqualTo(um("16:43:00"));
    }
}
