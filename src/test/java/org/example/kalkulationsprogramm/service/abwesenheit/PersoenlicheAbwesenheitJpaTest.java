package org.example.kalkulationsprogramm.service.abwesenheit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.BIS;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.HEUTE;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.VON;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.eingabe;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailSignature;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.OooReplyLog;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitBenutzerDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitStatus;
import org.example.kalkulationsprogramm.dto.abwesenheit.PersonAbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.PostfachHinweis;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.OooReplyLogRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.web.server.ResponseStatusException;

/** Persönliche Abwesenheit und Benutzerliste mit echter Datenbank (H2); heute ist der 01.12.2026. */
@DataJpaTest(showSql = false)
@RecordApplicationEvents
@Import({ PersoenlicheAbwesenheitService.class, AbwesenheitBenutzerListe.class, AbwesenheitSpeicherung.class,
        AbwesenheitSignatur.class, EmailSignatureService.class, FesteUhr.class })
public class PersoenlicheAbwesenheitJpaTest {

    @Autowired TestEntityManager em;
    @Autowired PersoenlicheAbwesenheitService service;
    @Autowired AbwesenheitBenutzerListe liste;
    @Autowired OutOfOfficeScheduleRepository notizen;
    @Autowired OooReplyLogRepository protokoll;
    @Autowired ApplicationEvents ereignisse;

    private EmailAbsender maxPostfach;
    private FrontendUserProfile max;
    private FrontendUserProfile erika;

    @BeforeEach
    void benutzerAnlegen() {
        maxPostfach = em.persist(AbwesenheitTestdaten.postfach("max@mustermann.example"));
        max = benutzer("Max Mustermann", maxPostfach, true);
        erika = benutzer("Erika Musterfrau", null, true);
    }

    private FrontendUserProfile benutzer(String name, EmailAbsender postfach, boolean aktiv) {
        FrontendUserProfile p = new FrontendUserProfile();
        p.setDisplayName(name);
        p.setEmailAbsender(postfach);
        p.setActive(aktiv);
        return em.persist(p);
    }

    private OutOfOfficeSchedule notiz(FrontendUserProfile besitzer, LocalDate von, LocalDate bis, boolean aktiv) {
        OutOfOfficeSchedule n = AbwesenheitTestdaten.notiz(von, bis, aktiv);
        n.setBenutzer(besitzer);
        return em.persistAndFlush(n);
    }

    private void antwortVermerken(Long notizId) {
        OooReplyLog log = new OooReplyLog();
        log.setScheduleId(notizId);
        log.setSenderAddress("kunde@kundenfirma.example");
        log.setRepliedAt(LocalDateTime.of(2026, 12, 1, 8, 0));
        em.persistAndFlush(log);
    }

    private static void abgelehnt(org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf, String meldung) {
        assertThatThrownBy(aufruf).isInstanceOf(UngueltigeEingabeException.class).hasMessage(meldung);
    }

    private static void nichtDa(org.assertj.core.api.ThrowableAssert.ThrowingCallable aufruf) {
        assertThatThrownBy(aufruf).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(404));
    }

    @Test
    @DisplayName("Laden: laufende und künftige nach Beginn, Vergangenes nur gezählt, Vorschlag, Mitbenutzer, Signatur")
    void laden() {
        EmailSignature signatur = new EmailSignature();
        signatur.setName("Max");
        signatur.setHtml("<p>Max Mustermann</p>");
        max.setDefaultSignature(em.persist(signatur));
        benutzer("Moritz Mustermann", maxPostfach, true);
        benutzer("Ehemaliger Mustermann", maxPostfach, false);
        notiz(max, VON, BIS, true);
        notiz(max, HEUTE.minusDays(3), HEUTE, false);
        notiz(max, HEUTE.minusDays(9), HEUTE.minusDays(1), true);
        notiz(erika, VON, BIS, true);

        PersonAbwesenheitDto person = service.laden(max.getId());

        assertThat(person.name()).isEqualTo("Max Mustermann");
        assertThat(person.postfach().emailAdresse()).isEqualTo("max@mustermann.example");
        assertThat(person.postfachHinweis()).isNull();
        assertThat(person.mitbenutzer()).containsExactly("Moritz Mustermann");
        assertThat(person.eintraege()).extracting(AbwesenheitDto::status)
                .containsExactly(AbwesenheitStatus.AUS, AbwesenheitStatus.GEPLANT);
        assertThat(person.vergangeneAnzahl()).isEqualTo(1);
        assertThat(person.signaturHtml()).contains("Max Mustermann");
        assertThat(person.vorschlag().betreff()).isEqualTo("Automatische Antwort: {{subject}}");
        assertThat(person.vorschlag().nachricht()).contains("Ich bin vom {{start}} bis {{ende}} nicht erreichbar.");
        assertThat(person.firmenurlaub()).isNull();
    }

    @Test
    @DisplayName("Laden: ohne Postfach mit Hinweis; nächster eingeschalteter Firmenurlaub für alle Postfächer")
    void ladenOhnePostfach() {
        for (boolean aktiv : new boolean[] { false, true }) {
            OutOfOfficeSchedule betrieb = AbwesenheitTestdaten.notiz(aktiv ? VON : HEUTE, BIS, aktiv);
            betrieb.setAllePostfaecher(true);
            em.persist(betrieb);
        }
        em.persistAndFlush(AbwesenheitTestdaten.notiz(HEUTE, BIS, true)); // Altbestand ohne Postfach

        PersonAbwesenheitDto person = service.laden(erika.getId());

        assertThat(person.postfach()).isNull();
        assertThat(person.postfachHinweis()).isEqualTo(PostfachHinweis.KEIN_POSTFACH);
        assertThat(person.eintraege()).isEmpty();
        assertThat(person.signaturHtml()).isNull();
        assertThat(person.firmenurlaub().von()).isEqualTo(VON);
        assertThat(person.firmenurlaub().status()).isEqualTo(AbwesenheitStatus.GEPLANT);
    }

    @Test
    @DisplayName("Anlegen: Standard-Betreff, neutraler Titel, keine feste Signatur, Meldung nur beim eigenen Speichern")
    void anlegen() {
        AbwesenheitDto dto = service.speichern(max.getId(), eingabe(null, VON, BIS, true), true);

        OutOfOfficeSchedule n = em.getEntityManager().find(OutOfOfficeSchedule.class, dto.id());
        assertThat(n.getBenutzer().getId()).isEqualTo(max.getId());
        assertThat(n.getTitle()).isEqualTo("Abwesenheit");
        assertThat(n.isSignaturAnhaengen()).isTrue();
        assertThat(n.getSignature()).isNull();
        assertThat(dto.betreff()).isEqualTo("Automatische Antwort: {{subject}}");
        assertThat(dto.status()).isEqualTo(AbwesenheitStatus.GEPLANT);
        assertThat(ereignisse.stream(EigeneAbwesenheitGespeichert.class))
                .containsExactly(new EigeneAbwesenheitGespeichert(max.getId(), VON, BIS));

        service.speichern(max.getId(), eingabe(null, BIS.plusDays(1), BIS.plusDays(2), true), false);
        assertThat(ereignisse.stream(EigeneAbwesenheitGespeichert.class)).hasSize(1);
    }

    @Test
    @DisplayName("Alte Notiz speichern: feste Signatur und verräterischer Titel fallen weg, vorher meldet sie „Signatur an“")
    void altbestandSpeichern() {
        EmailSignature alt = new EmailSignature();
        alt.setName("Alt");
        alt.setHtml("<p>Alt</p>");
        em.persist(alt);
        OutOfOfficeSchedule n = notiz(max, VON, BIS, true);
        n.setSignature(alt);
        em.flush();
        assertThat(service.laden(max.getId()).eintraege().getFirst().signaturAnhaengen()).isTrue();

        AbwesenheitDto dto = service.speichern(max.getId(),
                new AbwesenheitSpeichern(n.getId(), VON, BIS, true, "{{title}}", "Text", false), true);

        assertThat(n.getSignature()).isNull();
        assertThat(n.getTitle()).isEqualTo("Abwesenheit");
        assertThat(dto.signaturAnhaengen()).isFalse();
        assertThat(dto.betreff()).isEqualTo("{{subject}}");
    }

    @Test
    @DisplayName("Zwei eingeschaltete dürfen sich nicht überschneiden, ausgeschaltet oder nahtlos schon")
    void ueberschneidung() {
        OutOfOfficeSchedule vorhanden = notiz(max, VON, BIS, true);
        notiz(erika, LocalDate.of(2026, 1, 1), LocalDate.of(2027, 12, 31), true);

        abgelehnt(() -> service.speichern(max.getId(), eingabe(null, BIS, BIS.plusDays(3), true), true),
                "In diesem Zeitraum gibt es schon eine Abwesenheit (23.12.2026 bis 10.01.2027). "
                        + "Bitte ändere diese oder wähl andere Tage.");
        service.speichern(max.getId(), eingabe(null, BIS, BIS.plusDays(3), false), true);
        service.speichern(max.getId(), eingabe(null, BIS.plusDays(1), BIS.plusDays(3), true), true);
        service.speichern(max.getId(), eingabe(vorhanden.getId(), VON.minusDays(1), BIS, true), true);
    }

    @Test
    @DisplayName("Ohne Postfach nie, mit stummem Postfach nur ausgeschaltet; Text je nachdem, wer speichert")
    void ohnePostfach() {
        abgelehnt(() -> service.speichern(erika.getId(), eingabe(null, VON, BIS, true), true),
                "Dir ist noch kein Postfach zugeordnet. Das macht ein Admin in der Benutzerverwaltung.");
        abgelehnt(() -> service.speichern(erika.getId(), eingabe(null, VON, BIS, false), false),
                "Diesem Benutzer ist noch kein Postfach zugeordnet.");

        maxPostfach.setLaeuftAus(true);
        assertThat(service.laden(max.getId()).postfachHinweis()).isEqualTo(PostfachHinweis.ANTWORTET_NICHT);
        abgelehnt(() -> service.speichern(max.getId(), eingabe(null, VON, BIS, true), true),
                "Dieses Postfach verschickt keine automatischen Antworten.");
        assertThat(service.speichern(max.getId(), eingabe(null, VON, BIS, false), true).status()).isEqualTo(AbwesenheitStatus.AUS);
    }

    @Test
    @DisplayName("Fremde, unbekannte und Betriebs-Notizen: 404 beim Ändern und Löschen")
    void fremdeNotizen() {
        Long fremd = notiz(erika, VON, BIS, true).getId();
        Long betrieb = em.persistAndFlush(AbwesenheitTestdaten.notiz(VON, BIS, true)).getId();

        for (Long id : List.of(fremd, betrieb, 999_999L)) {
            nichtDa(() -> service.speichern(max.getId(), eingabe(id, VON, BIS, true), true));
            nichtDa(() -> service.loeschen(max.getId(), id));
        }
        assertThat(notizen.findById(fremd)).isPresent();
        max.setActive(false);
        nichtDa(() -> service.laden(max.getId()));
        nichtDa(() -> service.laden(999_999L));
        nichtDa(() -> service.speichern(max.getId(), eingabe(null, VON, BIS, true), false));
    }

    @Test
    void loeschen() {
        OutOfOfficeSchedule n = notiz(max, VON, BIS, true);
        antwortVermerken(n.getId());

        service.loeschen(max.getId(), n.getId());
        em.flush();

        assertThat(notizen.count()).isZero();
        assertThat(protokoll.count()).isZero();
    }

    @Test
    @DisplayName("Antwort-Protokoll: Verlängern lässt es stehen, ein ganz neuer Zeitraum zählt neu")
    void protokollZaehltNeu() {
        OutOfOfficeSchedule n = notiz(max, VON, BIS, true);
        OutOfOfficeSchedule andere = notiz(erika, VON, BIS, true);
        antwortVermerken(n.getId());
        antwortVermerken(andere.getId());

        service.speichern(max.getId(), eingabe(n.getId(), BIS, BIS.plusDays(9), true), true);
        assertThat(protokoll.count()).isEqualTo(2);

        service.speichern(max.getId(), eingabe(n.getId(), VON.plusYears(1), BIS.plusYears(1), true), true);
        assertThat(protokoll.findAll()).extracting(OooReplyLog::getScheduleId).containsExactly(andere.getId());
    }

    @Test
    @DisplayName("Vergangene: neueste zuerst, seitenweise")
    void vergangene() {
        for (int i = 1; i <= 3; i++) {
            notiz(max, HEUTE.minusDays(10L * i), HEUTE.minusDays(10L * i - 1), true);
        }
        notiz(max, VON, BIS, true);
        notiz(erika, HEUTE.minusDays(5), HEUTE.minusDays(5), true);

        var seite = service.vergangene(max.getId(), 0, 2);
        assertThat(seite.gesamt()).isEqualTo(3);
        assertThat(seite.eintraege()).extracting(AbwesenheitDto::von).containsExactly(HEUTE.minusDays(10), HEUTE.minusDays(20));
        assertThat(seite.eintraege()).extracting(AbwesenheitDto::status).containsOnly(AbwesenheitStatus.ABGELAUFEN);
        assertThat(service.vergangene(max.getId(), 0, 5000).seitenGroesse()).isEqualTo(100);
    }

    @Test
    @DisplayName("Benutzerliste: aktive nach Name, laufende vor nächster, Suche auch nach dem Mitarbeiter, % ist Text")
    void benutzerListe() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Erika");
        m.setNachname("Beispiel");
        erika.setMitarbeiter(em.persist(m));
        benutzer("Alt Ausgeschaltet", null, false);
        notiz(max, VON, BIS, true);
        notiz(max, HEUTE.minusDays(1), HEUTE, true);
        notiz(max, HEUTE.minusDays(9), HEUTE.minusDays(8), true);
        notiz(max, HEUTE.minusDays(2), HEUTE.plusDays(9), false);

        var alle = liste.seite(0, 25, null);

        assertThat(alle.gesamt()).isEqualTo(2);
        assertThat(alle.eintraege()).extracting(AbwesenheitBenutzerDto::name).containsExactly("Erika Musterfrau", "Max Mustermann");
        AbwesenheitBenutzerDto zeileMax = alle.eintraege().get(1);
        assertThat(zeileMax.emailAdresse()).isEqualTo("max@mustermann.example");
        assertThat(zeileMax.naechste().bis()).isEqualTo(HEUTE);
        assertThat(zeileMax.naechste().status()).isEqualTo(AbwesenheitStatus.AKTIV);
        assertThat(alle.eintraege().get(0).naechste()).isNull();
        assertThat(alle.eintraege().get(0).postfachHinweis()).isEqualTo(PostfachHinweis.KEIN_POSTFACH);

        assertThat(liste.seite(0, 25, " MUSTERF ").eintraege()).hasSize(1);
        assertThat(liste.seite(0, 25, "erika beispiel").eintraege()).hasSize(1);
        assertThat(liste.seite(0, 25, "%").eintraege()).isEmpty();
        assertThat(liste.seite(0, 25, "' OR '1'='1").eintraege()).isEmpty();
        assertThat(liste.seite(1, 1, "").eintraege()).extracting(AbwesenheitBenutzerDto::name).containsExactly("Max Mustermann");
    }

    @Test
    @DisplayName("Benutzerliste braucht für 30 Benutzer nicht mehr Abfragen als für 3 (kein N+1)")
    void benutzerListeOhneNPlusEins() {
        for (int i = 0; i < 30; i++) {
            notiz(benutzer("Mustermann " + i, em.persist(AbwesenheitTestdaten.postfach("m" + i + "@mustermann.example")), true), VON, BIS, true);
        }
        em.flush();
        long wenige = abfragen(() -> liste.seite(0, 3, null));
        long viele = abfragen(() -> liste.seite(0, 25, null));
        assertThat(viele).isEqualTo(wenige);
    }

    private long abfragen(Runnable arbeit) {
        em.clear();
        Statistics s = em.getEntityManager().getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        s.setStatisticsEnabled(true);
        s.clear();
        arbeit.run();
        return s.getPrepareStatementCount();
    }
}
