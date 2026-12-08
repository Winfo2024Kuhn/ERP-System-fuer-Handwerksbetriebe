package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.util.SeitenAnfrage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.Page;

/**
 * Liste „Lohnabrechnungen im System“: Filter Jahr, Monat und Steuerberater, Seiten und Sortierung
 * (Monat absteigend, dann Name) werden in der Datenbank gebildet.
 */
@DataJpaTest(showSql = false)
class LohnabrechnungSucheTest {

    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired LohnabrechnungRepository abrechnungen;
    @Autowired TestEntityManager entityManager;

    private SteuerberaterKontakt kanzlei;
    private Mitarbeiter max;
    private Mitarbeiter erika;

    @BeforeEach
    void daten() {
        kanzlei = new SteuerberaterKontakt();
        kanzlei.setName("Muster Steuerberatung");
        kanzlei.setEmail("kanzlei@example.org");
        entityManager.persistAndFlush(kanzlei);
        max = person("Max", "Mustermann", "max-suche");
        erika = person("Erika", "Beispiel", "erika-suche");
        abrechnung(max, 2026, 3, kanzlei);
        abrechnung(erika, 2026, 3, null);
        abrechnung(max, 2026, 5, null);
        abrechnung(erika, 2026, 1, kanzlei);
        abrechnung(max, 2025, 3, kanzlei);
    }

    @Test
    void ganzesJahrNachMonatAbsteigendDannName() {
        Page<Lohnabrechnung> seite = abrechnungen.suche(2026, null, null, SeitenAnfrage.von(0, 25, 100, null));

        assertThat(seite.getTotalElements()).isEqualTo(4);
        assertThat(seite.getContent()).extracting(l -> l.getMonat() + " " + l.getMitarbeiter().getNachname())
                .containsExactly("5 Mustermann", "3 Beispiel", "3 Mustermann", "1 Beispiel");
    }

    @Test
    void filtertNachMonatUndSteuerberater() {
        assertThat(abrechnungen.suche(2026, 3, null, SeitenAnfrage.von(0, 25, 100, null)).getContent())
                .hasSize(2).allMatch(l -> l.getMonat() == 3 && l.getJahr() == 2026);
        assertThat(abrechnungen.suche(2026, null, kanzlei.getId(), SeitenAnfrage.von(0, 25, 100, null))
                .getContent()).extracting(Lohnabrechnung::getMonat).containsExactly(3, 1);
        assertThat(abrechnungen.suche(2026, 3, kanzlei.getId(), SeitenAnfrage.von(0, 25, 100, null))
                .getContent()).singleElement().satisfies(l -> {
                    assertThat(l.getMitarbeiter().getVorname()).isEqualTo("Max");
                    assertThat(l.getSteuerberater().getName()).isEqualTo("Muster Steuerberatung");
                });
        assertThat(abrechnungen.suche(2026, 12, null, SeitenAnfrage.von(0, 25, 100, null))).isEmpty();
    }

    @Test
    void schneidetSeitenUndZaehltAlle() {
        Page<Lohnabrechnung> zweite = abrechnungen.suche(2026, null, null, SeitenAnfrage.von(1, 3, 100, null));

        assertThat(zweite.getTotalElements()).isEqualTo(4);
        assertThat(zweite.getContent()).singleElement()
                .satisfies(l -> assertThat(l.getMonat()).isEqualTo(1));
        assertThat(abrechnungen.suche(2026, null, null, SeitenAnfrage.von(9, 3, 100, null)).getContent())
                .isEmpty();
    }

    private Mitarbeiter person(String vorname, String nachname, String token) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setAnmeldeCodeHash(org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeHash.von(token));
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        return mitarbeiter.saveAndFlush(m);
    }

    private void abrechnung(Mitarbeiter m, int jahr, int monat, SteuerberaterKontakt steuerberater) {
        Lohnabrechnung l = new Lohnabrechnung();
        l.setMitarbeiter(m);
        l.setJahr(jahr);
        l.setMonat(monat);
        l.setSteuerberater(steuerberater);
        l.setGespeicherterDateiname("lohn-" + jahr + "-" + monat + "-" + System.nanoTime() + ".pdf");
        l.setBruttolohn(new BigDecimal("3000.00"));
        l.setImportDatum(LocalDateTime.of(2026, 10, 1, 8, 0));
        abrechnungen.saveAndFlush(l);
    }
}
