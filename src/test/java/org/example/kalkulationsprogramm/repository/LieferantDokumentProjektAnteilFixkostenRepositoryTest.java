package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.KostenstellenTyp;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link LieferantDokumentProjektAnteilRepository#findAktiveFixkostenAnteileImJahr(int)} muss genau
 * die Anteile liefern, die {@link LieferantDokumentProjektAnteil#isStreckungAktivFuerJahr(int)} im
 * Speicher gewählt hätte – nur noch in der Datenbank statt über alle Anteile.
 */
@DataJpaTest
class LieferantDokumentProjektAnteilFixkostenRepositoryTest {

    @Autowired private LieferantDokumentProjektAnteilRepository repo;
    @Autowired private LieferantDokumentRepository dokumentRepository;
    @Autowired private LieferantenRepository lieferantenRepository;
    @Autowired private KostenstelleRepository kostenstelleRepository;

    private LieferantDokument dokument;
    private Kostenstelle fix;

    @BeforeEach
    void setUp() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setLieferantenname("Muster Lieferant GmbH");
        lieferant = lieferantenRepository.saveAndFlush(lieferant);
        LieferantDokument doc = new LieferantDokument();
        doc.setLieferant(lieferant);
        doc.setTyp(LieferantDokumentTyp.RECHNUNG);
        doc.setUploadDatum(LocalDateTime.now());
        dokument = dokumentRepository.saveAndFlush(doc);
        fix = kostenstelle("Miete", true);
    }

    @Test
    @DisplayName("Gleiche Auswahl wie isStreckungAktivFuerJahr, für alle Streckungsfälle")
    void gleicheRegelWieImSpeicher() {
        List<LieferantDokumentProjektAnteil> alle = new ArrayList<>();
        Integer[] startJahre = {null, 2024, 2025, 2026};
        Integer[] jahre = {1, 0, 3};
        for (Integer start : startJahre) {
            for (Integer streckung : jahre) {
                alle.add(anteil(fix, start, streckung));
            }
        }

        for (int jahr = 2023; jahr <= 2029; jahr++) {
            int pruefJahr = jahr;
            List<Long> erwartet = alle.stream().filter(a -> a.isStreckungAktivFuerJahr(pruefJahr))
                    .map(LieferantDokumentProjektAnteil::getId).sorted().toList();
            List<Long> gefunden = repo.findAktiveFixkostenAnteileImJahr(jahr).stream()
                    .map(LieferantDokumentProjektAnteil::getId).sorted().toList();
            assertThat(gefunden).as("Jahr %d", jahr).isEqualTo(erwartet);
        }
    }

    @Test
    @DisplayName("Nur Fixkosten-Kostenstellen, Anteile ohne Kostenstelle fehlen")
    void nurFixkosten() {
        LieferantDokumentProjektAnteil miete = anteil(fix, 2025, 1);
        anteil(kostenstelle("Baustelle", false), 2025, 1);
        anteil(null, 2025, 1);

        List<LieferantDokumentProjektAnteil> gefunden = repo.findAktiveFixkostenAnteileImJahr(2025);

        assertThat(gefunden).extracting(LieferantDokumentProjektAnteil::getId).containsExactly(miete.getId());
        // Die Kostenstelle ist mitgeladen.
        assertThat(gefunden.get(0).getKostenstelle().getBezeichnung()).isEqualTo("Miete");
    }

    private Kostenstelle kostenstelle(String name, boolean istFixkosten) {
        Kostenstelle ks = new Kostenstelle();
        ks.setBezeichnung(name);
        ks.setTyp(KostenstellenTyp.GEMEINKOSTEN);
        ks.setIstFixkosten(istFixkosten);
        return kostenstelleRepository.saveAndFlush(ks);
    }

    private LieferantDokumentProjektAnteil anteil(Kostenstelle ks, Integer startJahr, Integer streckungJahre) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setDokument(dokument);
        a.setKostenstelle(ks);
        a.setBerechneterBetrag(new BigDecimal("1200.00"));
        a.setStreckungStartJahr(startJahr);
        a.setStreckungJahre(streckungJahre);
        return repo.saveAndFlush(a);
    }
}
