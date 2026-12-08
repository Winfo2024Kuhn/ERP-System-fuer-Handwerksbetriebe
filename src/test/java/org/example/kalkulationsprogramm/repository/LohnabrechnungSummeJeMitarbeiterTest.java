package org.example.kalkulationsprogramm.repository;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Aggregat für den Stundensatz-Rechner: Summe Brutto und verschiedene Monate je Mitarbeiter, eine Abfrage. */
@DataJpaTest(showSql = false)
class LohnabrechnungSummeJeMitarbeiterTest {

    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired LohnabrechnungRepository abrechnungen;

    @Test
    void summeUndVerschiedeneMonateJeMitarbeiterNurImJahr() {
        Mitarbeiter max = person("Max", "max");
        Mitarbeiter erika = person("Erika", "erika");
        abrechnung(max, 2026, 1, "3000.00");
        abrechnung(max, 2026, 2, "3000.00");
        abrechnung(max, 2026, 2, "500.00");   // Korrektur im selben Monat: zählt zur Summe, nicht als Monat
        abrechnung(max, 2025, 12, "9999.00"); // anderes Jahr
        abrechnung(erika, 2026, 3, null);     // ohne Brutto

        List<Object[]> zeilen = abrechnungen.summeUndMonateJeMitarbeiter(2026);

        assertThat(zeilen).hasSize(2);
        Object[] fuerMax = zeilen.stream().filter(z -> max.getId().equals(z[0])).findFirst().orElseThrow();
        assertThat((BigDecimal) fuerMax[1]).isEqualByComparingTo("6500.00");
        assertThat(((Number) fuerMax[2]).intValue()).isEqualTo(2);
        Object[] fuerErika = zeilen.stream().filter(z -> erika.getId().equals(z[0])).findFirst().orElseThrow();
        assertThat((BigDecimal) fuerErika[1]).isEqualByComparingTo("0");
        assertThat(((Number) fuerErika[2]).intValue()).isEqualTo(1);
        assertThat(abrechnungen.summeUndMonateJeMitarbeiter(2030)).isEmpty();
    }

    private Mitarbeiter person(String vorname, String token) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        m.setAnmeldeCodeHash(org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeHash.von(token));
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        return mitarbeiter.saveAndFlush(m);
    }

    private void abrechnung(Mitarbeiter m, int jahr, int monat, String brutto) {
        Lohnabrechnung l = new Lohnabrechnung();
        l.setMitarbeiter(m);
        l.setJahr(jahr);
        l.setMonat(monat);
        l.setGespeicherterDateiname("lohn-" + jahr + "-" + monat + "-" + System.nanoTime() + ".pdf");
        l.setBruttolohn(brutto == null ? null : new BigDecimal(brutto));
        l.setImportDatum(LocalDateTime.of(2026, 10, 1, 8, 0));
        abrechnungen.saveAndFlush(l);
    }
}
