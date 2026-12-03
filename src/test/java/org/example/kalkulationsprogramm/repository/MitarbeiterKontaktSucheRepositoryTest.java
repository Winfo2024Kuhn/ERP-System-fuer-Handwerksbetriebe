package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.util.LikeMuster;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Empfänger-Vorschläge im E-Mail-Center: Suche nach aktiven Mitarbeitern mit E-Mail. */
@DataJpaTest(showSql = false)
class MitarbeiterKontaktSucheRepositoryTest {

    private static final PageRequest SEITE = PageRequest.of(0, 20);

    @Autowired
    MitarbeiterRepository repository;

    @Test
    void findetNachVornameNachnameGanzemNamenUndEmailOhneGrossKlein() {
        Mitarbeiter max = person("Max", "Mustermann", "max@beispiel.de", MitarbeiterArt.MENSCH, true);

        assertThat(suche("MUSTER")).extracting(MitarbeiterKontaktTreffer::id).containsExactly(max.getId());
        assertThat(suche("max")).extracting(MitarbeiterKontaktTreffer::id).containsExactly(max.getId());
        assertThat(suche("max muster")).extracting(MitarbeiterKontaktTreffer::id).containsExactly(max.getId());
        assertThat(suche("@beispiel")).extracting(MitarbeiterKontaktTreffer::id).containsExactly(max.getId());
        assertThat(suche("erika")).isEmpty();

        MitarbeiterKontaktTreffer treffer = suche("muster").get(0);
        assertThat(treffer.vorname()).isEqualTo("Max");
        assertThat(treffer.nachname()).isEqualTo("Mustermann");
        assertThat(treffer.email()).isEqualTo("max@beispiel.de");
    }

    @Test
    void nurAktiveMenschenMitEmail() {
        Mitarbeiter aktiv = person("Max", "Mustermann", "max@beispiel.de", MitarbeiterArt.MENSCH, true);
        person("Moritz", "Mustermann", "moritz@beispiel.de", MitarbeiterArt.MENSCH, false);
        person("Muster", "Maschine", "maschine@beispiel.de", MitarbeiterArt.SYSTEM, true);
        person("Mia", "Mustermann", null, MitarbeiterArt.MENSCH, true);
        person("Mila", "Mustermann", "   ", MitarbeiterArt.MENSCH, true);

        assertThat(suche("muster")).extracting(MitarbeiterKontaktTreffer::id).containsExactly(aktiv.getId());
    }

    @Test
    void sortiertNachNachnameVornameUndBegrenzt() {
        Mitarbeiter b = person("Max", "Mustermann", "max@beispiel.de", MitarbeiterArt.MENSCH, true);
        Mitarbeiter a = person("Erika", "Musterfrau", "erika@beispiel.de", MitarbeiterArt.MENSCH, true);
        Mitarbeiter c = person("Anna", "Mustermann", "anna@beispiel.de", MitarbeiterArt.MENSCH, true);

        assertThat(suche("muster")).extracting(MitarbeiterKontaktTreffer::id)
                .containsExactly(a.getId(), c.getId(), b.getId());
        assertThat(repository.sucheKontakte(LikeMuster.enthaelt("muster"), PageRequest.of(0, 2))).hasSize(2);
    }

    @Test
    void platzhalterUndSqlZeichenWerdenWoertlichGesucht() {
        person("Max", "Mustermann", "max@beispiel.de", MitarbeiterArt.MENSCH, true);
        Mitarbeiter prozent = person("Erika", "50%Muster", "erika@beispiel.de", MitarbeiterArt.MENSCH, true);

        assertThat(suche("%")).extracting(MitarbeiterKontaktTreffer::id).containsExactly(prozent.getId());
        assertThat(suche("_")).isEmpty();
        assertThat(suche("'; DROP TABLE mitarbeiter; --")).isEmpty();
        assertThat(repository.count()).isEqualTo(2);
    }

    private List<MitarbeiterKontaktTreffer> suche(String text) {
        return repository.sucheKontakte(LikeMuster.enthaelt(text), SEITE);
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
