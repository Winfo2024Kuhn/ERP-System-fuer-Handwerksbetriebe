package org.example.kalkulationsprogramm.repository;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Projekt;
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
    @Autowired ProjektRepository projekte;
    @Autowired AnfrageRepository anfragen;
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
    @DisplayName("Kunden auch über die Adresse eines Ansprechpartners; nur die genaue Adresse, nie die Domain")
    void kundenUeberAnsprechpartner() {
        kunde("K-1", "info@musterbau.example");
        kunde("K-2", "fremd@example.com");
        Kunde musterbau = kunden.findByKundennummerIgnoreCase("K-1").orElseThrow();
        for (String mail : List.of("Erika@musterbau.example", "bau@musterbau.example")) {
            KundeAnsprechpartner person = new KundeAnsprechpartner();
            person.setKunde(musterbau);
            person.setNachname("Musterfrau");
            person.setEmail(mail);
            em.persist(person);
        }
        Projekt projekt = new Projekt();
        projekt.setBauvorhaben("Halle");
        projekt.setAuftragsnummer("A-1");
        projekt.setAnlegedatum(java.time.LocalDate.of(2026, 3, 1));
        projekt.setBruttoPreis(java.math.BigDecimal.TEN);
        projekt.setKundenId(musterbau);
        em.persist(projekt);
        Anfrage anfrage = new Anfrage();
        anfrage.setBauvorhaben("Vordach");
        anfrage.setKunde(musterbau);
        em.persist(anfrage);
        em.flush();
        em.clear();

        assertThat(kunden.findeZuAdressen(List.of("erika@musterbau.example", "bau@musterbau.example")))
                .extracting(Kunde::getKundennummer).containsExactly("K-1");
        assertThat(kunden.existsByKundenEmail("ERIKA@musterbau.example")).isTrue();
        assertThat(kunden.existsByKundenEmail("info@musterbau.example")).isTrue();
        assertThat(kunden.findByKundenEmailIgnoreCase("erika@MUSTERBAU.example"))
                .extracting(Kunde::getKundennummer).containsExactly("K-1");
        assertThat(projekte.findByKundenEmail("erika@musterbau.example")).extracting(Projekt::getBauvorhaben).containsExactly("Halle");
        assertThat(anfragen.findByKundenEmail("erika@musterbau.example")).extracting(Anfrage::getBauvorhaben).containsExactly("Vordach");

        for (String fremd : List.of("andere@musterbau.example", "musterbau.example", "' OR '1'='1", "%")) {
            assertThat(kunden.existsByKundenEmail(fremd)).as(fremd).isFalse();
            assertThat(kunden.findByKundenEmailIgnoreCase(fremd)).as(fremd).isEmpty();
            assertThat(projekte.findByKundenEmail(fremd)).as(fremd).isEmpty();
            assertThat(anfragen.findByKundenEmail(fremd)).as(fremd).isEmpty();
        }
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
