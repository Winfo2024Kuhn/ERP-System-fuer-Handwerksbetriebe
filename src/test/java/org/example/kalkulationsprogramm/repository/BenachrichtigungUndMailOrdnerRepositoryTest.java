package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BenachrichtigungErledigt;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

/** Erledigte Glocken-Einträge und die Ordner Spam/Newsletter (ohne zugeordnete Mails). */
@DataJpaTest
@org.springframework.context.annotation.Import(FristOrdnerAbfragen.class)
class BenachrichtigungUndMailOrdnerRepositoryTest {

    @Autowired private BenachrichtigungErledigtRepository erledigtRepository;
    @Autowired private FrontendUserProfileRepository benutzerRepository;
    @Autowired private EmailRepository emailRepository;
    @Autowired private FristOrdnerAbfragen fristOrdnerAbfragen;

    private FrontendUserProfile benutzer(String kuerzel) {
        FrontendUserProfile b = new FrontendUserProfile();
        b.setDisplayName("Max Mustermann " + kuerzel);
        b.setShortCode(kuerzel);
        return benutzerRepository.save(b);
    }

    private BenachrichtigungErledigt erledigt(FrontendUserProfile benutzer, String schluessel, LocalDateTime am) {
        BenachrichtigungErledigt e = new BenachrichtigungErledigt();
        e.setBenutzer(benutzer);
        e.setSchluessel(schluessel);
        e.setErledigtAm(am);
        return erledigtRepository.saveAndFlush(e);
    }

    @Test
    void erledigteEintraegeJeBenutzerUndAlteWerdenGeloescht() {
        FrontendUserProfile max = benutzer("MM");
        FrontendUserProfile erika = benutzer("EM");
        LocalDateTime jetzt = LocalDateTime.of(2026, 10, 11, 9, 0);
        erledigt(max, "TERMIN:1", jetzt);
        erledigt(max, "LIEFERSCHEIN:2", jetzt.minusDays(50));
        erledigt(erika, "TERMIN:1", jetzt);
        erledigt(max, "ANFRAGE_WEBSEITE:3", jetzt.minusDays(90));
        erledigt(max, "ABWESENHEIT_VORSCHLAG:4", jetzt.minusDays(90));
        erledigt(max, "ORGANIGRAMM:4-M-1", jetzt.minusDays(90));
        erledigt(max, "WERKSTOFFZEUGNIS_PRUEFEN:4-2", jetzt.minusDays(90));
        erledigt(max, "RECHNUNG_NEU_AUFTEILEN:4-9", jetzt.minusDays(90));

        assertThat(erledigtRepository.findByBenutzerId(max.getId()))
                .extracting(BenachrichtigungErledigt::getSchluessel)
                .containsExactlyInAnyOrder("TERMIN:1", "LIEFERSCHEIN:2", "ANFRAGE_WEBSEITE:3", "ABWESENHEIT_VORSCHLAG:4",
                        "ORGANIGRAMM:4-M-1", "WERKSTOFFZEUGNIS_PRUEFEN:4-2", "RECHNUNG_NEU_AUFTEILEN:4-9");
        assertThat(erledigtRepository.findByBenutzerIdAndSchluesselIn(max.getId(), List.of("TERMIN:1", "TERMIN:9")))
                .singleElement().satisfies(e -> assertThat(e.getSchluessel()).isEqualTo("TERMIN:1"));

        // Eine erledigte Webseiten-Anfrage und ein weggeklickter Vorschlag bleiben erledigt, auch wenn sie alt sind.
        assertThat(erledigtRepository.deleteAelterAls(jetzt.minusDays(45), "ANFRAGE_WEBSEITE:%", "ABWESENHEIT_VORSCHLAG:%",
                "ORGANIGRAMM:%", "WERKSTOFFZEUGNIS_PRUEFEN:%", "RECHNUNG_NEU_AUFTEILEN:%")).isEqualTo(1);
        assertThat(erledigtRepository.findByBenutzerId(max.getId()))
                .extracting(BenachrichtigungErledigt::getSchluessel)
                .containsExactlyInAnyOrder("TERMIN:1", "ANFRAGE_WEBSEITE:3", "ABWESENHEIT_VORSCHLAG:4",
                        "ORGANIGRAMM:4-M-1", "WERKSTOFFZEUGNIS_PRUEFEN:4-2", "RECHNUNG_NEU_AUFTEILEN:4-9");
        assertThat(erledigtRepository.findByBenutzerId(erika.getId())).hasSize(1);
    }

    @Test
    void schluesselJeBenutzerNurEinmal() {
        FrontendUserProfile max = benutzer("MX");
        erledigt(max, "TERMIN:1", LocalDateTime.now());
        assertThatThrownBy(() -> erledigt(max, "TERMIN:1", LocalDateTime.now()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Email mail(String id, boolean spam, boolean newsletter, EmailZuordnungTyp zuordnung, boolean gelesen) {
        Email e = new Email();
        e.setMessageId("<" + id + "@example.org>");
        e.setSubject(id);
        e.setFromAddress("kunde@example.org");
        e.setDirection(EmailDirection.IN);
        org.example.kalkulationsprogramm.service.einordnung.EinordnungTestHilfe.setzeKategorie(e, spam ? org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie.SPAM
                : newsletter ? org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie.NEWSLETTER : org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie.POSTEINGANG);
        e.setZuordnungTyp(zuordnung);
        e.setRead(gelesen);
        e.setSentAt(LocalDateTime.of(2026, 10, 1, 8, 0));
        return emailRepository.save(e);
    }

    @Test
    void spamUndNewsletterOrdnerOhneZugeordneteMails() {
        mail("spam-frei", true, false, EmailZuordnungTyp.KEINE, false);
        mail("spam-gelesen", true, false, EmailZuordnungTyp.KEINE, true);
        mail("spam-projekt", true, false, EmailZuordnungTyp.PROJEKT, false);
        mail("news-frei", false, true, EmailZuordnungTyp.KEINE, false);
        mail("news-lieferant", false, true, EmailZuordnungTyp.LIEFERANT, false);
        emailRepository.flush();

        LocalDateTime ohneFrist = LocalDateTime.of(1900, 1, 1, 0, 0);
        FristOrdnerAbfragen.Leser admin = new FristOrdnerAbfragen.Leser(null, null);
        assertThat(fristOrdnerAbfragen.seite(org.example.kalkulationsprogramm.domain.EmailOrdner.SPAM, ohneFrist,
                admin, false, 0, 10)).extracting(Email::getSubject)
                .containsExactlyInAnyOrder("spam-frei", "spam-gelesen");
        assertThat(fristOrdnerAbfragen.seite(org.example.kalkulationsprogramm.domain.EmailOrdner.NEWSLETTER,
                ohneFrist, admin, false, 0, 10)).extracting(Email::getSubject).containsExactly("news-frei");
    }
}
