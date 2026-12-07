package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/** Mitarbeiter-Übersicht in Seiten: dieselben Personen wie {@code findMenschen()}, Suche und Seiten in der DB. */
@DataJpaTest(showSql = false)
class MitarbeiterSeiteRepositoryTest {

    @Autowired MitarbeiterRepository repository;
    @Autowired TestEntityManager em;

    @Test
    void alleMenschenAuchAusgeschiedeneNachNameSortiertMitGesamtzahl() {
        Mitarbeiter a = person("Max", "Mustermann", "max@beispiel.de", MitarbeiterArt.MENSCH, true);
        Mitarbeiter b = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, false);
        person("Muster", "Maschine", null, MitarbeiterArt.SYSTEM, true);
        Mitarbeiter c = person("Anna", "Beispiel", null, MitarbeiterArt.MENSCH, true);

        Page<Long> erste = repository.findMenschenIds(PageRequest.of(0, 2));
        Page<Long> zweite = repository.findMenschenIds(PageRequest.of(1, 2));

        // Beispiel, Musterfrau, Mustermann
        assertThat(erste.getContent()).containsExactly(c.getId(), b.getId());
        assertThat(zweite.getContent()).containsExactly(a.getId());
        assertThat(erste.getTotalElements()).isEqualTo(3);
        assertThat(repository.findMenschen()).extracting(Mitarbeiter::getId)
                .containsExactlyInAnyOrder(a.getId(), b.getId(), c.getId());
    }

    @Test
    void sortiertNachNachnameDannVornameOhneGrossKleinStabilUeberDieSeitengrenze() {
        Mitarbeiter maxM = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true);
        Mitarbeiter annaM = person("anna", "mustermann", null, MitarbeiterArt.MENSCH, true);
        Mitarbeiter erika = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, true);
        Mitarbeiter bert = person("Bert", "Albers", null, MitarbeiterArt.MENSCH, true);
        Mitarbeiter maxZwilling = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true);

        List<Long> reihenfolge = new java.util.ArrayList<>();
        for (int seite = 0; seite < 3; seite++) { // 5 Personen, 2 je Seite
            reihenfolge.addAll(repository.findMenschenIds(PageRequest.of(seite, 2)).getContent());
        }

        assertThat(reihenfolge).containsExactly(bert.getId(), erika.getId(), annaM.getId(), maxM.getId(),
                maxZwilling.getId());
        assertThat(repository.sucheMenschenIds(LikeMuster.enthaelt("muster"), PageRequest.of(1, 2)).getContent())
                .containsExactly(maxM.getId(), maxZwilling.getId());
    }

    @Test
    void sucheUeberVornameNachnameGanzenNamenUndEmailOhneGrossKlein() {
        Mitarbeiter max = person("Max", "Mustermann", "max@beispiel.de", MitarbeiterArt.MENSCH, true);
        Mitarbeiter erika = person("Erika", "Musterfrau", "erika@firma.de", MitarbeiterArt.MENSCH, false);
        person("Muster", "Maschine", null, MitarbeiterArt.SYSTEM, true);

        assertThat(suche("MUSTER")).containsExactly(erika.getId(), max.getId());
        assertThat(suche("max muster")).containsExactly(max.getId());
        assertThat(suche("@firma")).containsExactly(erika.getId());
        assertThat(suche("%")).isEmpty();
        assertThat(suche("'; DROP TABLE mitarbeiter; --")).isEmpty();
        assertThat(repository.sucheMenschenIds(LikeMuster.enthaelt("muster"), PageRequest.of(0, 1))
                .getTotalElements()).isEqualTo(2);
    }

    @Test
    void detailsMitAbteilungenFuerDieSeite() {
        Abteilung werkstatt = new Abteilung();
        werkstatt.setName("Werkstatt");
        em.persist(werkstatt);
        Mitarbeiter max = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true);
        max.getAbteilungen().add(werkstatt);
        repository.saveAndFlush(max);
        Mitarbeiter erika = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, true);
        em.clear();

        List<Mitarbeiter> details = repository.findMitDetailsByIdIn(List.of(max.getId(), erika.getId()));

        assertThat(details).extracting(Mitarbeiter::getId).containsExactlyInAnyOrder(max.getId(), erika.getId());
        assertThat(details).filteredOn(m -> m.getId().equals(max.getId())).singleElement()
                .satisfies(m -> assertThat(m.getAbteilungen()).extracting(Abteilung::getName).containsExactly("Werkstatt"));
    }

    private List<Long> suche(String text) {
        return repository.sucheMenschenIds(LikeMuster.enthaelt(text), PageRequest.of(0, 24)).getContent();
    }

    private Mitarbeiter person(String vorname, String nachname, String email, MitarbeiterArt art, boolean aktiv) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setEmail(email);
        m.setArt(art);
        m.setAktiv(aktiv);
        return repository.saveAndFlush(m);
    }
}
