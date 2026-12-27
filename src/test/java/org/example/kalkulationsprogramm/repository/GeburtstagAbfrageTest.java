package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.KundeAnsprechpartner;
import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.GeburtstagAbfrage.Treffer;
import org.example.kalkulationsprogramm.service.terminkalender.geburtstag.GeburtstagArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;

/** Geburtstage per Monat/Tag in der Datenbank – nie alles laden. Dummy-Daten: Max Mustermann. */
@DataJpaTest
@Import(GeburtstagAbfrage.class)
class GeburtstagAbfrageTest {

    @Autowired private GeburtstagAbfrage abfrage;
    @Autowired private EntityManager em;

    @Test
    void findetNurImBereich_nurAktive_undNieGesperrteOderAnonymisierteKunden() {
        mitarbeiter("Max", LocalDate.of(1980, 12, 17), true);
        mitarbeiter("Inaktiv", LocalDate.of(1980, 12, 17), false);
        mitarbeiter("Januar", LocalDate.of(1980, 1, 17), true);
        Kunde kunde = kunde("Muster GmbH", LocalDate.of(1975, 12, 15));
        ansprechpartner(kunde, "Erika", "Musterfrau", LocalDate.of(1971, 12, 16));
        ansprechpartner(kunde, null, "Januar Beispiel", LocalDate.of(1971, 1, 16));
        Kunde gesperrt = kunde("Gesperrt", LocalDate.of(1975, 12, 15));
        gesperrt.setGesperrtAm(LocalDateTime.of(2026, 1, 1, 0, 0));
        Kunde anonym = kunde("Anonym", LocalDate.of(1975, 12, 15));
        anonym.setAnonymisiertAm(LocalDateTime.of(2026, 1, 1, 0, 0));
        ansprechpartner(gesperrt, "Otto", "Gesperrt", LocalDate.of(1975, 12, 15));
        ansprechpartner(anonym, "Otto", "Anonym", LocalDate.of(1975, 12, 15));
        Lieferanten aktiv = lieferant("Muster Stahl GmbH", null);
        Lieferanten inaktiv = lieferant("Alt GmbH", false);
        kontakt(aktiv, "Moritz", "Muster", LocalDate.of(1970, 12, 20));
        kontakt(inaktiv, "Otto", "Muster", LocalDate.of(1970, 12, 20));
        em.flush();

        assertThat(abfrage.zwischen(1214, 1220))
                .extracting(Treffer::art, Treffer::name, Treffer::firma)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(GeburtstagArt.MITARBEITER, "Max Mustermann", null),
                        org.assertj.core.groups.Tuple.tuple(GeburtstagArt.KUNDE, "Muster GmbH", null),
                        org.assertj.core.groups.Tuple.tuple(GeburtstagArt.KUNDE_ANSPRECHPARTNER, "Erika Musterfrau", "Muster GmbH"),
                        org.assertj.core.groups.Tuple.tuple(GeburtstagArt.LIEFERANT_ANSPRECHPARTNER, "Moritz Muster",
                                "Muster Stahl GmbH"));
        assertThat(abfrage.zwischen(1221, 1231)).isEmpty();
        assertThat(abfrage.zwischen(101, 131)).extracting(Treffer::name).containsExactlyInAnyOrder("Januar Mustermann", "Januar Beispiel");
        assertThat(abfrage.zwischen(1214, 1220)).filteredOn(t -> t.art() == GeburtstagArt.KUNDE
                        || t.art() == GeburtstagArt.KUNDE_ANSPRECHPARTNER)
                .extracting(Treffer::kundeId).containsExactly(kunde.getId(), kunde.getId());
    }

    private void mitarbeiter(String vorname, LocalDate geburtstag, boolean aktiv) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        m.setGeburtstag(geburtstag);
        m.setAktiv(aktiv);
        em.persist(m);
    }

    private Kunde kunde(String name, LocalDate geburtstag) {
        Kunde k = new Kunde();
        k.setKundennummer("K-" + name);
        k.setName(name);
        k.setGeburtstag(geburtstag);
        em.persist(k);
        return k;
    }

    private void ansprechpartner(Kunde kunde, String vorname, String nachname, LocalDate geburtstag) {
        KundeAnsprechpartner a = new KundeAnsprechpartner();
        a.setKunde(kunde);
        a.setVorname(vorname);
        a.setNachname(nachname);
        a.setGeburtstag(geburtstag);
        em.persist(a);
    }

    private Lieferanten lieferant(String name, Boolean aktiv) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name);
        l.setIstAktiv(aktiv);
        em.persist(l);
        return l;
    }

    private void kontakt(Lieferanten lieferant, String vorname, String nachname, LocalDate geburtstag) {
        LieferantAnsprechpartner a = new LieferantAnsprechpartner();
        a.setLieferant(lieferant);
        a.setVorname(vorname);
        a.setNachname(nachname);
        a.setGeburtstag(geburtstag);
        em.persist(a);
    }
}
