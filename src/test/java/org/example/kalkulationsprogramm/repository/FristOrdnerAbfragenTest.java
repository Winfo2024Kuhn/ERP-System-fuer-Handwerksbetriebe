package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailGelesen;
import org.example.kalkulationsprogramm.domain.EmailOrdner;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.repository.FristOrdnerAbfragen.Leser;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungQuelle;
import org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;

/**
 * Ordner Spam, Newsletter und Papierkorb mit 30-Tage-Frist: Filter, Sichtbarkeit, „ungelesen“,
 * Sortierung und Seitenschnitt laufen in der Datenbank. Spam/Newsletter zählen ab
 * {@code eingeordnet_am}, der Papierkorb ab {@code deleted_at}. Nur Dummy-Daten.
 */
@DataJpaTest
@Import(FristOrdnerAbfragen.class)
class FristOrdnerAbfragenTest {

    private static final LocalDateTime AB = LocalDateTime.of(2026, 11, 13, 0, 0);
    private static final Leser ADMIN_GEMEINSAM = new Leser(null, null);

    @Autowired private FristOrdnerAbfragen abfragen;
    @Autowired private EmailRepository emailRepository;
    @Autowired private FrontendUserProfileRepository benutzerRepository;
    @Autowired private EmailAbsenderRepository postfachRepository;
    @Autowired private EntityManager entityManager;

    private FrontendUserProfile max;
    private EmailAbsender eigenesPostfach;
    private EmailAbsender fremdesPostfach;
    private int laufendeNummer;

    @BeforeEach
    void setUp() {
        max = new FrontendUserProfile();
        max.setDisplayName("Max Mustermann");
        max.setUsername("max");
        max = benutzerRepository.save(max);
        eigenesPostfach = postfach("max@mustermann.example");
        fremdesPostfach = postfach("erika@mustermann.example");
    }

    @Test
    void spamZeigtNurDieLetzten30TageNeuesteZuerst() {
        mail(EinordnungKategorie.SPAM, "alt", AB.minusDays(1), 1);
        mail(EinordnungKategorie.SPAM, "grenze", AB, 2);
        mail(EinordnungKategorie.SPAM, "neu", AB.plusDays(3), 3);
        mail(EinordnungKategorie.NEWSLETTER, "newsletter", AB.plusDays(1), 4);
        mail(EinordnungKategorie.SPAM, "papierkorb", AB.plusDays(1), 5).setDeletedAt(AB.plusDays(2));
        mail(EinordnungKategorie.SPAM, "zugeordnet", AB.plusDays(1), 6).setZuordnungTyp(EmailZuordnungTyp.PROJEKT);
        entityManager.flush();

        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, ADMIN_GEMEINSAM, false, 0, 10))
                .extracting(Email::getSubject).containsExactly("neu", "grenze");
        assertThat(abfragen.zaehle(EmailOrdner.SPAM, AB, ADMIN_GEMEINSAM, false)).isEqualTo(2);
        assertThat(abfragen.seite(EmailOrdner.NEWSLETTER, AB, ADMIN_GEMEINSAM, false, 0, 10))
                .extracting(Email::getSubject).containsExactly("newsletter");
    }

    @Test
    void sortiertNachSendedatumNichtNachEinordnung() {
        mail(EinordnungKategorie.SPAM, "frueh-gesendet-spaet-eingeordnet", AB.plusDays(5), 1);
        mail(EinordnungKategorie.SPAM, "spaet-gesendet-frueh-eingeordnet", AB.plusDays(1), 9);
        entityManager.flush();

        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, ADMIN_GEMEINSAM, false, 0, 10))
                .extracting(Email::getSubject)
                .containsExactly("spaet-gesendet-frueh-eingeordnet", "frueh-gesendet-spaet-eingeordnet");
    }

    @Test
    void seitenschnittMitOffsetUndLimit() {
        for (int i = 1; i <= 5; i++) {
            mail(EinordnungKategorie.NEWSLETTER, "n" + i, AB.plusDays(1), i);
        }
        entityManager.flush();

        assertThat(abfragen.seite(EmailOrdner.NEWSLETTER, AB, ADMIN_GEMEINSAM, false, 1, 2))
                .extracting(Email::getSubject).containsExactly("n4", "n3");
        assertThat(abfragen.seite(EmailOrdner.NEWSLETTER, AB, ADMIN_GEMEINSAM, false, 4, 2))
                .extracting(Email::getSubject).containsExactly("n1");
    }

    @Test
    void papierkorbNachLoeschdatumUndUnabhaengigVonDerKategorie() {
        mail(EinordnungKategorie.POSTEINGANG, "alt-geloescht", AB.minusDays(90), 1).setDeletedAt(AB.minusDays(1));
        mail(EinordnungKategorie.SPAM, "spam-geloescht", AB.minusDays(90), 2).setDeletedAt(AB.plusDays(1));
        mail(EinordnungKategorie.POSTEINGANG, "frisch-geloescht", AB.minusDays(90), 3).setDeletedAt(AB.plusDays(4));
        mail(EinordnungKategorie.POSTEINGANG, "nicht-geloescht", AB.plusDays(1), 4);
        entityManager.flush();

        assertThat(abfragen.seite(EmailOrdner.TRASH, AB, ADMIN_GEMEINSAM, false, 0, 10))
                .extracting(Email::getSubject).containsExactly("frisch-geloescht", "spam-geloescht");
        assertThat(abfragen.zaehle(EmailOrdner.TRASH, AB, ADMIN_GEMEINSAM, false)).isEqualTo(2);
    }

    @Test
    void ungelesenGiltJeBenutzerUndGesendeteMailsSindNieUngelesen() {
        mail(EinordnungKategorie.SPAM, "offen", AB.plusDays(1), 1);
        gelesenVon(max, mail(EinordnungKategorie.SPAM, "von-max-gelesen", AB.plusDays(1), 2));
        mail(EinordnungKategorie.SPAM, "von-jemand-geoeffnet", AB.plusDays(1), 3).setRead(true);
        mail(EinordnungKategorie.SPAM, "gesendet", AB.plusDays(1), 4).setDirection(EmailDirection.OUT);
        entityManager.flush();

        Leser maxAlles = new Leser(max.getId(), null);
        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, maxAlles, true, 0, 10))
                .extracting(Email::getSubject).containsExactly("von-jemand-geoeffnet", "offen");
        assertThat(abfragen.zaehle(EmailOrdner.SPAM, AB, maxAlles, true)).isEqualTo(2);
        assertThat(abfragen.zaehle(EmailOrdner.SPAM, AB, ADMIN_GEMEINSAM, true))
                .as("ohne Benutzer zählt das gemeinsame Feld").isEqualTo(2);
        assertThat(abfragen.alleUngelesenen(EmailOrdner.SPAM, AB, maxAlles))
                .extracting(Email::getSubject).containsExactlyInAnyOrder("offen", "von-jemand-geoeffnet");
    }

    @Test
    void nurMailsAusSichtbarenPostfaechern() {
        mail(EinordnungKategorie.SPAM, "eigenes", AB.plusDays(1), 1).ordnePostfachZu(eigenesPostfach, "INBOX", 1L);
        mail(EinordnungKategorie.SPAM, "fremdes", AB.plusDays(1), 2).ordnePostfachZu(fremdesPostfach, "INBOX", 2L);
        Email beide = mail(EinordnungKategorie.SPAM, "beide", AB.plusDays(1), 3);
        beide.ordnePostfachZu(eigenesPostfach, "INBOX", 3L);
        beide.ordnePostfachZu(fremdesPostfach, "INBOX", 3L);
        mail(EinordnungKategorie.SPAM, "ohne-postfach", AB.plusDays(1), 4);
        entityManager.flush();

        Leser eingeschraenkt = new Leser(max.getId(), Set.of(eigenesPostfach.getId()));
        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, eingeschraenkt, false, 0, 10))
                .extracting(Email::getSubject).containsExactly("ohne-postfach", "beide", "eigenes");
        assertThat(abfragen.zaehle(EmailOrdner.SPAM, AB, eingeschraenkt, false)).isEqualTo(3);
        assertThat(abfragen.seite(EmailOrdner.SPAM, AB, new Leser(max.getId(), Set.of()), false, 0, 10))
                .as("kein Postfach freigegeben: nur Mails ohne Postfach")
                .extracting(Email::getSubject).containsExactly("ohne-postfach");
        assertThat(abfragen.zaehle(EmailOrdner.SPAM, AB, new Leser(max.getId(), null), false))
                .as("Admin sieht alles").isEqualTo(4);
    }

    @Test
    void andereOrdnerHabenKeineFrist() {
        assertThat(FristOrdnerAbfragen.hatFrist(EmailOrdner.SPAM)).isTrue();
        assertThat(FristOrdnerAbfragen.hatFrist(EmailOrdner.NEWSLETTER)).isTrue();
        assertThat(FristOrdnerAbfragen.hatFrist(EmailOrdner.TRASH)).isTrue();
        assertThat(FristOrdnerAbfragen.hatFrist(EmailOrdner.INBOX)).isFalse();
        assertThatThrownBy(() -> abfragen.seite(EmailOrdner.INBOX, AB, ADMIN_GEMEINSAM, false, 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Email mail(EinordnungKategorie kategorie, String betreff, LocalDateTime eingeordnetAm, int sendeTag) {
        Email e = new Email();
        e.setMessageId("<" + betreff + "-" + (++laufendeNummer) + "@frist.example>");
        e.setSubject(betreff);
        e.setFromAddress("werbung@spam.example");
        e.setDirection(EmailDirection.IN);
        e.setSentAt(AB.minusDays(60).plusDays(sendeTag));
        EinordnungTestHilfe.setzeKategorie(e, kategorie, EinordnungQuelle.AUTOMATISCH, eingeordnetAm);
        return emailRepository.save(e);
    }

    private EmailAbsender postfach(String adresse) {
        EmailAbsender p = new EmailAbsender();
        p.setEmailAdresse(adresse);
        return postfachRepository.save(p);
    }

    private void gelesenVon(FrontendUserProfile benutzer, Email email) {
        EmailGelesen g = new EmailGelesen();
        g.setBenutzer(benutzer);
        g.setEmail(email);
        g.setGelesenAm(AB);
        entityManager.persist(g);
    }
}
