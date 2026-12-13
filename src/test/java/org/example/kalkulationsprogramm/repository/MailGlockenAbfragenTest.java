package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailGelesen;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import jakarta.persistence.EntityManager;

/**
 * Glocke für Spam und Newsletter: gezählt wird in der Datenbank, geladen werden nur die jüngsten
 * Mails. Gleiche Regeln wie bisher in Java – eingehend, nicht im Papierkorb, nicht zugeordnet,
 * ungelesen (je Benutzer bzw. gemeinsam) und im sichtbaren Postfach. Nur Dummy-Daten.
 */
@DataJpaTest
class MailGlockenAbfragenTest {

    private static final LocalDateTime BASIS = LocalDateTime.of(2026, 12, 1, 8, 0);

    @Autowired private MailGlockenAbfragen abfragen;
    @Autowired private EmailRepository emailRepository;
    @Autowired private FrontendUserProfileRepository benutzerRepository;
    @Autowired private EmailAbsenderRepository postfachRepository;
    @Autowired private EntityManager entityManager;

    private FrontendUserProfile max;
    private EmailAbsender eigenesPostfach;
    private EmailAbsender fremdesPostfach;

    @BeforeEach
    void setUp() {
        max = new FrontendUserProfile();
        max.setDisplayName("Max Mustermann");
        max.setUsername("max");
        max = benutzerRepository.save(max);
        eigenesPostfach = postfach("max@mustermann.example");
        fremdesPostfach = postfach("erika@mustermann.example");
    }

    private EmailAbsender postfach(String adresse) {
        EmailAbsender p = new EmailAbsender();
        p.setEmailAdresse(adresse);
        return postfachRepository.save(p);
    }

    private Email spam(String betreff, int minuten) {
        Email e = new Email();
        e.setMessageId("<" + betreff + "@glocke.example>");
        e.setSubject(betreff);
        e.setFromAddress("werbung@spam.example");
        e.setDirection(EmailDirection.IN);
        e.setSentAt(BASIS.plusMinutes(minuten));
        EinordnungTestHilfe.setzeKategorie(e, EinordnungKategorie.SPAM);
        return emailRepository.save(e);
    }

    private void gelesenVon(FrontendUserProfile benutzer, Email email) {
        EmailGelesen g = new EmailGelesen();
        g.setBenutzer(benutzer);
        g.setEmail(email);
        g.setGelesenAm(BASIS);
        entityManager.persist(g);
    }

    @Test
    void zaehltNurUngeleseneEingehendeFreieMailsDesBenutzersUndLaedtDieJuengsten() {
        spam("alt", 1);
        spam("mitte", 2);
        spam("neu", 3);
        gelesenVon(max, spam("gelesen", 4));
        spam("ausgang", 5).setDirection(EmailDirection.OUT);
        spam("papierkorb", 6).setDeletedAt(BASIS);
        Email zugeordnet = spam("zugeordnet", 7);
        zugeordnet.setZuordnungTyp(EmailZuordnungTyp.PROJEKT);
        Email newsletter = spam("newsletter", 8);
        EinordnungTestHilfe.setzeKategorie(newsletter, EinordnungKategorie.NEWSLETTER);
        entityManager.flush();

        MailGlockenAbfragen.Ergebnis ergebnis = abfragen.ungelesene(EinordnungKategorie.SPAM, max.getId(), null, 2);

        assertThat(ergebnis.anzahl()).isEqualTo(3);
        assertThat(ergebnis.juengste()).extracting(Email::getSubject).containsExactly("neu", "mitte");
        assertThat(abfragen.ungelesene(EinordnungKategorie.NEWSLETTER, max.getId(), null, 5).anzahl()).isEqualTo(1);
    }

    @Test
    void ohneBenutzerZaehltDasGemeinsameGelesenFeld() {
        spam("offen", 1);
        spam("geoeffnet", 2).setRead(true);
        entityManager.flush();

        MailGlockenAbfragen.Ergebnis ergebnis = abfragen.ungelesene(EinordnungKategorie.SPAM, null, null, 5);

        assertThat(ergebnis.anzahl()).isEqualTo(1);
        assertThat(ergebnis.juengste()).extracting(Email::getSubject).containsExactly("offen");
    }

    @Test
    void nurMailsAusSichtbarenPostfaechern() {
        spam("eigenes", 1).ordnePostfachZu(eigenesPostfach, "INBOX", 1L);
        spam("fremdes", 2).ordnePostfachZu(fremdesPostfach, "INBOX", 2L);
        Email beide = spam("beide", 3);
        beide.ordnePostfachZu(eigenesPostfach, "INBOX", 3L);
        beide.ordnePostfachZu(fremdesPostfach, "INBOX", 3L);
        spam("ohne-postfach", 4);
        entityManager.flush();

        MailGlockenAbfragen.Ergebnis ergebnis = abfragen.ungelesene(EinordnungKategorie.SPAM, max.getId(),
                Set.of(eigenesPostfach.getId()), 10);

        assertThat(ergebnis.anzahl()).isEqualTo(3);
        assertThat(ergebnis.juengste()).extracting(Email::getSubject)
                .containsExactly("ohne-postfach", "beide", "eigenes");
        assertThat(abfragen.ungelesene(EinordnungKategorie.SPAM, max.getId(), Set.of(), 10).juengste())
                .as("kein Postfach freigegeben: nur Mails ohne Postfach")
                .extracting(Email::getSubject).containsExactly("ohne-postfach");
        assertThat(abfragen.ungelesene(EinordnungKategorie.SPAM, max.getId(), null, 10).anzahl())
                .as("Admin sieht alles").isEqualTo(4);
    }

    @Test
    void ohneTrefferNullUndLeereListe() {
        MailGlockenAbfragen.Ergebnis ergebnis = abfragen.ungelesene(EinordnungKategorie.SPAM, max.getId(), null, 3);

        assertThat(ergebnis.anzahl()).isZero();
        assertThat(ergebnis.juengste()).isEqualTo(List.of());
    }
}
