package org.example.kalkulationsprogramm.repository;

import jakarta.persistence.EntityManager;
import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Abfragen der Kunden-Ansprechpartner auf H2: Sortierung, Obergrenze, Empfängersuche, Telefonlisten, die
 * Freitextsuchen über Kunden, Projekte und Anfragen. Gesperrte und anonymisierte Kunden tauchen nirgends auf.
 */
@DataJpaTest
class KundeAnsprechpartnerRepositoryTest {

    private static final Pageable SEITE = PageRequest.of(0, 50);

    @Autowired KundeAnsprechpartnerRepository repository;
    @Autowired KundeRepository kunden;
    @Autowired ProjektRepository projekte;
    @Autowired AnfrageRepository anfragen;
    @Autowired EntityManager em;

    private Kunde musterbau;
    private Kunde anderer;

    @BeforeEach
    void setUp() {
        musterbau = kunde("K-1", "Musterbau GmbH");
        anderer = kunde("K-2", "Beispiel KG");
        person(musterbau, "Max", "mustermann", "Bauleitung", null, "0171 1234567", false);
        person(musterbau, null, "Mustermann", "Zentrale", "0931 4444-0", null, false);
        person(musterbau, "Erika", "Zander", "Einkauf", "0931 4444-12", null, true);
        person(anderer, "Moritz", "Lager", null, null, null, false);
        Kunde gesperrt = kunde("K-3", "Gesperrt GmbH");
        person(gesperrt, "Otto", "Gesperrt", "Einkauf", "0931 1", "0171 1", true);
        gesperrt.setGesperrtAm(LocalDateTime.of(2026, 1, 1, 0, 0));
        Kunde anonym = kunde("K-4", "Anonym GmbH");
        person(anonym, "Otto", "Anonym", "Einkauf", "0931 2", "0171 2", true);
        anonym.setAnonymisiertAm(LocalDateTime.of(2026, 1, 1, 0, 0));
        projekt(musterbau, "Halle");
        projekt(anderer, "Carport");
        anfrage(musterbau, "Vordach");
        anfrage(anderer, "Zaun");
        em.flush();
        em.clear();
    }

    private Kunde kunde(String nummer, String name) {
        Kunde k = new Kunde();
        k.setKundennummer(nummer);
        k.setName(name);
        em.persist(k);
        return k;
    }

    private void person(Kunde kunde, String vorname, String nachname, String aufgabe, String telefon, String handy,
                        boolean haupt) {
        KundeAnsprechpartner a = new KundeAnsprechpartner();
        a.setKunde(kunde);
        a.setVorname(vorname);
        a.setNachname(nachname);
        a.setAufgabe(aufgabe);
        a.setTelefon(telefon);
        a.setMobiltelefon(handy);
        a.setEmail(vorname == null ? null : vorname.toLowerCase() + "@example.com");
        a.setHauptansprechpartner(haupt);
        repository.save(a);
    }

    private void projekt(Kunde kunde, String bauvorhaben) {
        Projekt p = new Projekt();
        p.setBauvorhaben(bauvorhaben);
        p.setAuftragsnummer("A-" + bauvorhaben);
        p.setAnlegedatum(LocalDate.of(2026, 3, 1));
        p.setBruttoPreis(BigDecimal.TEN);
        p.setKundenId(kunde);
        em.persist(p);
    }

    private void anfrage(Kunde kunde, String bauvorhaben) {
        Anfrage a = new Anfrage();
        a.setBauvorhaben(bauvorhaben);
        a.setKunde(kunde);
        em.persist(a);
    }

    private List<String> suche(String text) {
        return repository.sucheKontakte(LikeMuster.enthaelt(text), SEITE).stream().map(AnsprechpartnerTreffer::email).toList();
    }

    @Test
    @DisplayName("Liste: Hauptansprechpartner zuerst, dann Nachname, Vorname (leer zuerst); Obergrenze greift")
    void sortierungUndObergrenze() {
        assertThat(repository.findeFuerKunde(musterbau.getId(), SEITE))
                .extracting(a -> a.getVorname() + " " + a.getNachname())
                .containsExactly("Erika Zander", "null Mustermann", "Max mustermann");
        assertThat(repository.findeFuerKunde(musterbau.getId(), PageRequest.of(0, 2))).hasSize(2);
        assertThat(repository.findeFuerKunden(List.of(musterbau.getId(), anderer.getId()), SEITE)).hasSize(4);
    }

    @Test
    @DisplayName("Mehrere Kunden: Die gemeinsame Obergrenze schneidet nie den Hauptansprechpartner eines Kunden ab")
    void hauptansprechpartnerTrotzObergrenze() {
        person(anderer, "Petra", "Muster", null, null, null, true);

        assertThat(repository.findeFuerKunden(List.of(musterbau.getId(), anderer.getId()), PageRequest.of(0, 3)))
                .extracting(KundeAnsprechpartner::getNachname)
                .containsExactly("Zander", "Muster", "mustermann");
    }

    @Test
    @DisplayName("Finden nur beim eigenen Kunden, Hauptansprechpartner, Zählen, alle löschen")
    void findenUndLoeschen() {
        Long moritz = repository.findeFuerKunde(anderer.getId(), SEITE).getFirst().getId();
        assertThat(repository.findByIdAndKundeId(moritz, anderer.getId())).isPresent();
        assertThat(repository.findByIdAndKundeId(moritz, musterbau.getId())).isEmpty();
        assertThat(repository.findByKundeIdAndHauptansprechpartnerTrue(musterbau.getId()))
                .extracting(KundeAnsprechpartner::getNachname).containsExactly("Zander");
        assertThat(repository.loescheAlleVonKunde(musterbau.getId())).isEqualTo(3);
        assertThat(repository.countByKundeId(musterbau.getId())).isZero();
        assertThat(repository.countByKundeId(anderer.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("Empfängersuche: Name, E-Mail, Aufgabe, Kunde, Kundennummer; nur mit E-Mail, nie gesperrte Kunden")
    void empfaengersuche() {
        assertThat(suche("max MUSTER")).containsExactly("max@example.com");
        assertThat(suche("einkauf")).containsExactly("erika@example.com");
        assertThat(suche("erika@")).containsExactly("erika@example.com");
        assertThat(suche("musterbau")).containsExactly("erika@example.com", "max@example.com");
        assertThat(suche("k-2")).containsExactly("moritz@example.com");
        assertThat(suche("zentrale")).as("ohne E-Mail").isEmpty();
        assertThat(suche("otto")).as("gesperrt und anonymisiert").isEmpty();
        assertThat(suche("%")).isEmpty();
        assertThat(suche("'; DROP TABLE kunde; --")).isEmpty();
    }

    @Test
    @DisplayName("Anruferkennung und FRITZ!Box: nur Personen mit Nummer, nie gesperrte oder anonymisierte Kunden")
    void telefonlisten() {
        assertThat(repository.findeTelefonverzeichnis())
                .extracting(z -> z[0] + "/" + z[2] + "/" + z[4] + "/" + z[5] + "/" + z[7])
                .containsExactlyInAnyOrder(
                        musterbau.getId() + "/K-1/null/0171 1234567/mustermann",
                        musterbau.getId() + "/K-1/0931 4444-0/null/Mustermann",
                        musterbau.getId() + "/K-1/0931 4444-12/null/Zander");
        assertThat(repository.findeFuerTelefonbuch()).extracting(z -> z[2] + "@" + z[5])
                .containsExactlyInAnyOrder("mustermann@Musterbau GmbH", "Mustermann@Musterbau GmbH", "Zander@Musterbau GmbH");
    }

    @Test
    @DisplayName("Kundenliste: Freitext findet über jeden Ansprechpartner, der E-Mail-Filter über seine Adresse")
    void kundenliste() {
        for (String wort : List.of("zander", "bauleitung", "4444-12", "0171 1234", "max@example")) {
            assertThat(kunden.findAll(KundenSuche.spezifikation(wort, null, null, null, null, null), SEITE).getContent())
                    .as(wort).extracting(Kunde::getName).containsExactly("Musterbau GmbH");
        }
        assertThat(kunden.findAll(KundenSuche.spezifikation(null, null, null, null, "erika@example.com", null), SEITE)
                .getContent()).extracting(Kunde::getName).containsExactly("Musterbau GmbH");
        assertThat(kunden.findAll(KundenSuche.spezifikation("'; DROP TABLE kunde; --", null, null, null, null, null), SEITE)
                .getContent()).isEmpty();
    }

    @Test
    @DisplayName("Projekt- und Anfragensuche finden über jeden Ansprechpartner, jede Zeile einmal")
    void projekteUndAnfragen() {
        for (String wort : List.of("ZANDER", "Max muster", "4444", "erika@example")) {
            assertThat(projekte.searchByBauvorhabenOrKundeOrEmail(wort)).as(wort)
                    .extracting(Projekt::getBauvorhaben).containsExactly("Halle");
            assertThat(anfragen.searchByBauvorhabenOrKundeOrEmail(wort)).as(wort)
                    .extracting(Anfrage::getBauvorhaben).containsExactly("Vordach");
            assertThat(anfragen.search(wort, null, null, null, null)).as(wort)
                    .extracting(Anfrage::getBauvorhaben).containsExactly("Vordach");
        }
        assertThat(projekte.searchByBauvorhabenOrKundeOrEmail("' OR 1=1 --")).isEmpty();
    }
}
