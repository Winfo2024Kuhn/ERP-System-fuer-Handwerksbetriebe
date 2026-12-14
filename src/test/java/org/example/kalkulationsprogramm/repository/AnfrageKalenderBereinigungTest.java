package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.KalenderEintrag;
import org.example.kalkulationsprogramm.domain.KalenderEintragArt;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.service.terminkalender.AnfrageKalenderBereinigung;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;

/**
 * Anfrage löschen mit Rückmelde-Termin: Der Termin verschwindet, von Hand angelegte Termine verlieren nur den
 * Anfrage-Bezug – danach klappt das Löschen von Anfrage und verwaistem Kunden (Fremdschlüssel). Dummy-Daten.
 */
@DataJpaTest
@Import(AnfrageKalenderBereinigung.class)
class AnfrageKalenderBereinigungTest {

    @Autowired private AnfrageKalenderBereinigung bereinigung;
    @Autowired private AnfrageRepository anfrageRepository;
    @Autowired private KundeRepository kundeRepository;
    @Autowired private KalenderEintragRepository kalenderRepository;
    @Autowired private EntityManager em;

    @Test
    void fristWeg_handterminBleibtOhneAnfrage_anfrageUndKundeLassenSichLoeschen() {
        Kunde kunde = new Kunde();
        kunde.setKundennummer("K-1");
        kunde.setName("Max Mustermann");
        em.persist(kunde);
        Mitarbeiter max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        em.persist(max);
        Anfrage anfrage = new Anfrage();
        anfrage.setBauvorhaben("Carport");
        anfrage.setKunde(kunde);
        em.persist(anfrage);
        KalenderEintrag frist = eintrag(anfrage, null, KalenderEintragArt.ANFRAGE_FRIST, Set.of(max));
        frist.setKunde(kunde);
        KalenderEintrag handtermin = eintrag(anfrage, null, KalenderEintragArt.TERMIN, Set.of());
        em.flush();

        bereinigung.vorDemLoeschen(anfrage.getId());
        anfrageRepository.delete(anfrage);
        em.flush();
        kundeRepository.delete(kunde);
        em.flush();
        em.clear();

        assertThat(kalenderRepository.findById(frist.getId())).isEmpty();
        assertThat(kalenderRepository.findById(handtermin.getId()).orElseThrow().getAnfrage()).isNull();
        assertThat(anfrageRepository.findById(anfrage.getId())).isEmpty();
        assertThat(kundeRepository.findById(kunde.getId())).isEmpty();
    }

    private KalenderEintrag eintrag(Anfrage anfrage, Kunde kunde, KalenderEintragArt art, Set<Mitarbeiter> teilnehmer) {
        KalenderEintrag e = new KalenderEintrag();
        e.setTitel("Rückmeldung: Max Mustermann – Carport");
        e.setDatum(LocalDate.of(2026, 12, 18));
        e.setGanztaegig(true);
        e.setArt(art);
        e.setAnfrage(anfrage);
        e.setKunde(kunde);
        e.setTeilnehmer(new HashSet<>(teilnehmer));
        return kalenderRepository.save(e);
    }
}
