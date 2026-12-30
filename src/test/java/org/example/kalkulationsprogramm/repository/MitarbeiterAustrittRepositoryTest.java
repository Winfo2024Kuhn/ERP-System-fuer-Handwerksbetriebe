package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.dto.Position.PositionDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

/** Läuft mit H2 und über DatenbankKompatibilitaetPositionAustrittTest mit PostgreSQL. */
@DataJpaTest
public class MitarbeiterAustrittRepositoryTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 30);

    @Autowired private MitarbeiterRepository mitarbeiter;
    @Autowired private MitarbeiterPositionRepository positionen;

    private Mitarbeiter lege(LocalDate austritt, boolean aktiv, MitarbeiterArt art, MitarbeiterPosition position) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAustrittsdatum(austritt);
        m.setAktiv(aktiv);
        m.setArt(art);
        m.setPosition(position);
        return mitarbeiter.saveAndFlush(m);
    }

    @Test
    @DisplayName("Nur aktive Menschen, deren letzter Tag vor heute liegt")
    void vergangeneAustritte() {
        Long gestern = lege(HEUTE.minusDays(1), true, MitarbeiterArt.MENSCH, null).getId();
        Long heute = lege(HEUTE, true, MitarbeiterArt.MENSCH, null).getId();
        Long ohne = lege(null, true, MitarbeiterArt.MENSCH, null).getId();
        Long schon = lege(HEUTE.minusDays(9), false, MitarbeiterArt.MENSCH, null).getId();
        Long system = lege(HEUTE.minusDays(9), true, MitarbeiterArt.SYSTEM, null).getId();
        assertThat(mitarbeiter.findIdsMitVergangenemAustritt(HEUTE)).contains(gestern)
                .doesNotContain(heute, ohne, schon, system);
    }

    @Test
    @DisplayName("Positionen mit Anzahl, auch ausgeschiedene zählen; Namen ohne Groß- und Kleinschreibung")
    void positionen() {
        MitarbeiterPosition p = new MitarbeiterPosition();
        p.setName("Prüfposition");
        p.setBeschreibung("Dummy");
        positionen.saveAndFlush(p);
        lege(null, true, MitarbeiterArt.MENSCH, p);
        lege(null, false, MitarbeiterArt.MENSCH, p);
        assertThat(positionen.findMitAnzahl()).contains(new PositionDto(p.getId(), "Prüfposition", "Dummy", 2));
        assertThat(mitarbeiter.countByPosition_Id(p.getId())).isEqualTo(2);
        assertThat(positionen.existsByNameIgnoreCase("PRÜFPOSITION")).isTrue();
        assertThat(positionen.existsByNameIgnoreCaseAndIdNot("prüfposition", p.getId())).isFalse();
    }
}
