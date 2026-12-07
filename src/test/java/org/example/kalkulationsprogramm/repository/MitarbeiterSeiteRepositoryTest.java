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

/**
 * Mitarbeiter-Übersicht in Seiten: dieselben Personen wie {@code findMenschen()}; Suche, Abteilung, Aktiv,
 * Zählung und Seiten in der Datenbank.
 */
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

        Page<Long> erste = ohneFilter(0, 2);
        Page<Long> zweite = ohneFilter(1, 2);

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
            reihenfolge.addAll(ohneFilter(seite, 2).getContent());
        }

        assertThat(reihenfolge).containsExactly(bert.getId(), erika.getId(), annaM.getId(), maxM.getId(),
                maxZwilling.getId());
        assertThat(repository.filtereMenschenIds(LikeMuster.enthaelt("muster"), null, null, PageRequest.of(1, 2))
                .getContent()).containsExactly(maxM.getId(), maxZwilling.getId());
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
        assertThat(repository.filtereMenschenIds(LikeMuster.enthaelt("muster"), null, null, PageRequest.of(0, 1))
                .getTotalElements()).isEqualTo(2);
    }

    @Test
    void nurAktiveOderNurNichtAktiveMitPassenderGesamtzahl() {
        Mitarbeiter max = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true);
        Mitarbeiter erika = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, false);
        Mitarbeiter anna = person("Anna", "Beispiel", null, MitarbeiterArt.MENSCH, true);
        person("Muster", "Maschine", null, MitarbeiterArt.SYSTEM, true);

        Page<Long> aktive = repository.filtereMenschenIds(null, null, true, PageRequest.of(0, 24));
        Page<Long> ausgeschiedene = repository.filtereMenschenIds(null, null, false, PageRequest.of(0, 24));

        assertThat(aktive.getContent()).containsExactly(anna.getId(), max.getId());
        assertThat(aktive.getTotalElements()).isEqualTo(2);
        assertThat(ausgeschiedene.getContent()).containsExactly(erika.getId());
        assertThat(ausgeschiedene.getTotalElements()).isEqualTo(1);
    }

    @Test
    void nachAbteilungJedePersonHoechstensEinmalUnbekannteAbteilungLeer() {
        Abteilung werkstatt = abteilung("Werkstatt");
        Abteilung buero = abteilung("Büro");
        Mitarbeiter max = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true, werkstatt, buero);
        Mitarbeiter erika = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, true, buero);
        Mitarbeiter anna = person("Anna", "Beispiel", null, MitarbeiterArt.MENSCH, false, werkstatt);
        person("Bert", "Albers", null, MitarbeiterArt.MENSCH, true);

        Page<Long> inWerkstatt = repository.filtereMenschenIds(null, werkstatt.getId(), null, PageRequest.of(0, 24));
        Page<Long> imBuero = repository.filtereMenschenIds(null, buero.getId(), null, PageRequest.of(0, 24));

        assertThat(inWerkstatt.getContent()).containsExactly(anna.getId(), max.getId());
        assertThat(inWerkstatt.getTotalElements()).isEqualTo(2);
        assertThat(imBuero.getContent()).containsExactly(erika.getId(), max.getId());
        assertThat(imBuero.getTotalElements()).isEqualTo(2);
        assertThat(repository.filtereMenschenIds(null, 999_999L, null, PageRequest.of(0, 24)).getTotalElements())
                .isZero();
    }

    @Test
    void abteilungAktivUndSucheZusammenAuchAufDerZweitenSeite() {
        Abteilung werkstatt = abteilung("Werkstatt");
        Abteilung buero = abteilung("Büro");
        Mitarbeiter max = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true, werkstatt, buero);
        Mitarbeiter moritz = person("Moritz", "Mustermann", null, MitarbeiterArt.MENSCH, true, werkstatt);
        Mitarbeiter erika = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, true, werkstatt);
        person("Paula", "Musterfrau", null, MitarbeiterArt.MENSCH, false, werkstatt); // nicht aktiv
        person("Otto", "Mustermann", null, MitarbeiterArt.MENSCH, true, buero); // andere Abteilung
        person("Bert", "Albers", null, MitarbeiterArt.MENSCH, true, werkstatt); // Suche passt nicht

        String muster = LikeMuster.enthaelt("must");
        Page<Long> erste = repository.filtereMenschenIds(muster, werkstatt.getId(), true, PageRequest.of(0, 2));
        Page<Long> zweite = repository.filtereMenschenIds(muster, werkstatt.getId(), true, PageRequest.of(1, 2));

        assertThat(erste.getContent()).containsExactly(erika.getId(), max.getId());
        assertThat(zweite.getContent()).containsExactly(moritz.getId());
        assertThat(erste.getTotalElements()).isEqualTo(3);
    }

    @Test
    void detailsMitAbteilungenFuerDieSeite() {
        Abteilung werkstatt = abteilung("Werkstatt");
        Mitarbeiter max = person("Max", "Mustermann", null, MitarbeiterArt.MENSCH, true, werkstatt);
        Mitarbeiter erika = person("Erika", "Musterfrau", null, MitarbeiterArt.MENSCH, true);
        em.clear();

        List<Mitarbeiter> details = repository.findMitDetailsByIdIn(List.of(max.getId(), erika.getId()));

        assertThat(details).extracting(Mitarbeiter::getId).containsExactlyInAnyOrder(max.getId(), erika.getId());
        assertThat(details).filteredOn(m -> m.getId().equals(max.getId())).singleElement()
                .satisfies(m -> assertThat(m.getAbteilungen()).extracting(Abteilung::getName).containsExactly("Werkstatt"));
    }

    private Page<Long> ohneFilter(int seite, int groesse) {
        return repository.filtereMenschenIds(null, null, null, PageRequest.of(seite, groesse));
    }

    private List<Long> suche(String text) {
        return repository.filtereMenschenIds(LikeMuster.enthaelt(text), null, null, PageRequest.of(0, 24)).getContent();
    }

    private Abteilung abteilung(String name) {
        Abteilung abteilung = new Abteilung();
        abteilung.setName(name);
        return em.persistAndFlush(abteilung);
    }

    private Mitarbeiter person(String vorname, String nachname, String email, MitarbeiterArt art, boolean aktiv,
            Abteilung... abteilungen) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setEmail(email);
        m.setArt(art);
        m.setAktiv(aktiv);
        m.getAbteilungen().addAll(List.of(abteilungen));
        return repository.saveAndFlush(m);
    }
}
