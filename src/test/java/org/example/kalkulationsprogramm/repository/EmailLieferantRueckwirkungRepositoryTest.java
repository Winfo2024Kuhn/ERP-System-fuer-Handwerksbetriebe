package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import jakarta.persistence.EntityManager;

/**
 * Gezielte UPDATEs der rückwirkenden Lieferanten-Zuordnung: Sie überschreiben nichts, was ein Nutzer in der
 * Zwischenzeit an der Mail geändert hat. Alle Daten sind Dummy-Daten.
 */
@DataJpaTest
class EmailLieferantRueckwirkungRepositoryTest {

    @Autowired private EmailRepository emails;
    @Autowired private LieferantenRepository lieferanten;
    @Autowired private EntityManager em;
    private int naechsteId;

    private Lieferanten musterstahl() {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname("Musterstahl GmbH");
        l.setIstAktiv(true);
        return lieferanten.save(l);
    }

    private Email eingang() {
        Email email = new Email();
        email.setMessageId("<rueckwirkung-" + (++naechsteId) + "@example.com>");
        email.setDirection(EmailDirection.IN);
        email.setFromAddress("max@musterstahl-handel.example");
        email.setSentAt(LocalDateTime.of(2026, 9, 1, 8, 0));
        email.setPotentialInquiry(true);
        email.setInquiryScore(70);
        return emails.save(email);
    }

    @Test
    @DisplayName("Freie Mail wird zugeordnet; gelesen und Stern aus der Zwischenzeit bleiben erhalten")
    void ordnetFreieMailZuOhneNutzerAenderungZuUeberschreiben() {
        Lieferanten l = musterstahl();
        Email mail = eingang();
        em.flush();
        // Nutzer markiert die Mail, nachdem der Nachlauf sie geladen hat
        em.createQuery("UPDATE Email e SET e.isRead = true, e.isStarred = true WHERE e.id = :id")
                .setParameter("id", mail.getId()).executeUpdate();

        assertThat(emails.ordneLieferantZuWennFrei(mail.getId(), l)).isEqualTo(1);

        Email geladen = emails.findById(mail.getId()).orElseThrow();
        assertThat(geladen.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(geladen.getLieferant().getId()).isEqualTo(l.getId());
        assertThat(geladen.isPotentialInquiry()).isFalse();
        assertThat(geladen.getInquiryScore()).isZero();
        assertThat(geladen.isRead()).isTrue();
        assertThat(geladen.isStarred()).isTrue();
    }

    @Test
    @DisplayName("In der Zwischenzeit zugeordnet, gelöscht oder als Spam eingestuft: keine Zuordnung")
    void besetzteMailBleibtInRuhe() {
        Lieferanten l = musterstahl();
        Email anderweitig = eingang();
        Email geloescht = eingang();
        Email spam = eingang();
        em.flush();
        em.createQuery("UPDATE Email e SET e.zuordnungTyp = :typ WHERE e.id = :id")
                .setParameter("typ", EmailZuordnungTyp.ANFRAGE)
                .setParameter("id", anderweitig.getId()).executeUpdate();
        em.createQuery("UPDATE Email e SET e.deletedAt = CURRENT_TIMESTAMP WHERE e.id = :id")
                .setParameter("id", geloescht.getId()).executeUpdate();
        em.createQuery("UPDATE Email e SET e.einordnung.kategorie = :spam WHERE e.id = :id")
                .setParameter("spam", org.example.kalkulationsprogramm.service.einordnung.EinordnungKategorie.SPAM)
                .setParameter("id", spam.getId()).executeUpdate();

        assertThat(emails.ordneLieferantZuWennFrei(anderweitig.getId(), l)).isZero();
        assertThat(emails.ordneLieferantZuWennFrei(geloescht.getId(), l)).isZero();
        assertThat(emails.ordneLieferantZuWennFrei(spam.getId(), l)).isZero();
        assertThat(emails.findById(anderweitig.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.ANFRAGE);
    }

    @Test
    @DisplayName("Anfrage-Verdacht gezielt entfernen, ohne andere Spalten anzufassen")
    void entferntNurDenVerdacht() {
        Email mail = eingang();
        em.flush();
        em.createQuery("UPDATE Email e SET e.isStarred = true WHERE e.id = :id")
                .setParameter("id", mail.getId()).executeUpdate();

        assertThat(emails.entferneAnfrageVerdacht(List.of(mail.getId()))).isEqualTo(1);

        Email geladen = emails.findById(mail.getId()).orElseThrow();
        assertThat(geladen.isPotentialInquiry()).isFalse();
        assertThat(geladen.getInquiryScore()).isZero();
        assertThat(geladen.isStarred()).isTrue();
    }
}
