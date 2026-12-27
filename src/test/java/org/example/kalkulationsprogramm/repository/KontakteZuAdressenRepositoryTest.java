package org.example.kalkulationsprogramm.repository;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Kunden und Lieferanten zu den Empfänger-Adressen einer Mail, in je einer Abfrage (Namenstausch vor der KI). */
@DataJpaTest
class KontakteZuAdressenRepositoryTest {

    @Autowired KundeRepository kunden;
    @Autowired LieferantenRepository lieferanten;
    @Autowired EntityManager em;

    @Test
    @DisplayName("Kunden zu mehreren Adressen, jeder einmal und mit allen seinen Adressen")
    void kundenZuAdressen() {
        kunde("K-1", "Max.Mustermann@example.com", "max@example.org");
        kunde("K-2", "erika@example.com");
        kunde("K-3", "fremd@example.com");
        em.flush();
        em.clear();

        List<Kunde> treffer = kunden.findeZuAdressen(List.of("max.mustermann@example.com", "max@example.org", "erika@example.com"));

        assertThat(treffer).extracting(Kunde::getKundennummer).containsExactlyInAnyOrder("K-1", "K-2");
        assertThat(treffer.stream().flatMap(k -> k.getKundenEmails().stream()))
                .containsExactlyInAnyOrder("Max.Mustermann@example.com", "max@example.org", "erika@example.com");
    }

    @Test
    @DisplayName("Lieferanten über die eigene Adresse und über die eines Ansprechpartners")
    void lieferantenZuAdressen() {
        Lieferanten stahl = lieferant("Muster Stahl KG", "Zentrale@stahl.example");
        Lieferanten holz = lieferant("Holz Beispiel GmbH");
        lieferant("Glas Beispiel GmbH", "fremd@example.com");
        LieferantAnsprechpartner person = new LieferantAnsprechpartner();
        person.setLieferant(holz);
        person.setNachname("Beispiel");
        person.setEmail("Moritz@holz.example");
        em.persist(person);
        em.flush();
        em.clear();

        assertThat(lieferanten.findeZuAdressen(List.of("zentrale@stahl.example", "moritz@holz.example")))
                .extracting(Lieferanten::getId).containsExactly(stahl.getId(), holz.getId());
        assertThat(lieferanten.findeZuAdressen(List.of("' OR '1'='1"))).isEmpty();
    }

    private void kunde(String nummer, String... mails) {
        Kunde k = new Kunde();
        k.setKundennummer(nummer);
        k.setName("Max Mustermann");
        k.getKundenEmails().addAll(List.of(mails));
        em.persist(k);
    }

    private Lieferanten lieferant(String name, String... mails) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name);
        l.setIstAktiv(true);
        l.getKundenEmails().addAll(List.of(mails));
        em.persist(l);
        return l;
    }
}
