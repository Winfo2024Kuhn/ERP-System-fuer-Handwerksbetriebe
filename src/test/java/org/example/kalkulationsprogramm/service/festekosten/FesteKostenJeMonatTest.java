package org.example.kalkulationsprogramm.service.festekosten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.FesteKosten;
import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;
import org.example.kalkulationsprogramm.repository.FesteKostenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FesteKostenJeMonatTest {

    private final FesteKostenRepository repo = mock(FesteKostenRepository.class);
    private final FesteKostenJeMonat jeMonat = new FesteKostenJeMonat(repo);

    private static FesteKosten f(String betrag, FesteKostenRhythmus r, BwaKostengruppe g, String ab, String bis) {
        FesteKosten k = new FesteKosten();
        k.setBezeichnung("Dummy");
        k.setBetrag(new BigDecimal(betrag));
        k.setRhythmus(r);
        k.setKostengruppe(g);
        k.setAbMonat(LocalDate.parse(ab));
        k.setBisMonat(bis == null ? null : LocalDate.parse(bis));
        return k;
    }

    @BeforeEach
    void daten() {
        when(repo.geltendZwischen(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 1))).thenReturn(List.of(
                f("1000.00", FesteKostenRhythmus.MONATLICH, BwaKostengruppe.RAUM, "2026-03-01", "2026-04-01"),
                f("1200.00", FesteKostenRhythmus.JAEHRLICH, BwaKostengruppe.VERSICHERUNG_BEITRAG, "2025-01-01", null),
                f("100.00", FesteKostenRhythmus.VIERTELJAEHRLICH, BwaKostengruppe.VERSICHERUNG_BEITRAG, "2026-12-01", null)));
    }

    @Test
    void summeJeMonatVerteiltGleichmaessigUndBeachtetBeginnUndEnde() {
        Map<Integer, BigDecimal> summen = jeMonat.jeMonat(2026);

        assertThat(summen).hasSize(12);
        assertThat(summen.get(1)).isEqualByComparingTo("100.00");
        assertThat(summen.get(3)).isEqualByComparingTo("1100.00");
        assertThat(summen.get(5)).isEqualByComparingTo("100.00");
        assertThat(summen.get(12)).isEqualByComparingTo("133.33");
    }

    @Test
    void jahressummeJeKostengruppe() {
        Map<BwaKostengruppe, BigDecimal> gruppen = jeMonat.jahressummeJeGruppe(2026);

        assertThat(gruppen.get(BwaKostengruppe.RAUM)).isEqualByComparingTo("2000.00");
        assertThat(gruppen.get(BwaKostengruppe.VERSICHERUNG_BEITRAG)).isEqualByComparingTo("1233.33");
        assertThat(gruppen).doesNotContainKey(BwaKostengruppe.FAHRZEUG);
    }
}
