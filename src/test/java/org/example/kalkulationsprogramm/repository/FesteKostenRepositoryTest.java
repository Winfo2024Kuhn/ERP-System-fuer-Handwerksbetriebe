package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.BwaKostengruppe;
import org.example.kalkulationsprogramm.domain.FesteKosten;
import org.example.kalkulationsprogramm.domain.FesteKostenRhythmus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

/** Abfragen der festen Kosten gegen die echte Test-Datenbank. Dummy-Daten. */
@DataJpaTest
class FesteKostenRepositoryTest {

    @Autowired private FesteKostenRepository repository;

    private FesteKosten speichere(String bezeichnung, String ab, String bis, String konto) {
        FesteKosten f = new FesteKosten();
        f.setBezeichnung(bezeichnung);
        f.setBetrag(new BigDecimal("100.00"));
        f.setRhythmus(FesteKostenRhythmus.MONATLICH);
        f.setKostengruppe(BwaKostengruppe.RAUM);
        f.setAbMonat(LocalDate.parse(ab));
        f.setBisMonat(bis == null ? null : LocalDate.parse(bis));
        f.setBwaKontonummer(konto);
        return repository.saveAndFlush(f);
    }

    @Test
    void seiteLaufendeZuerstDannNachBezeichnungOhneGrossschreibung() {
        speichere("alte Miete", "2024-01-01", "2025-12-01", null);
        speichere("Versicherung", "2026-01-01", null, "4360");
        speichere("bankgebühren", "2026-01-01", "2026-12-01", "4970");
        speichere("Abgelaufen B", "2025-01-01", "2026-11-01", null);

        Page<FesteKosten> seite = repository.seite(LocalDate.of(2026, 12, 1), PageRequest.of(0, 3));

        assertThat(seite.getContent()).extracting(FesteKosten::getBezeichnung)
                .containsExactly("bankgebühren", "Versicherung", "Abgelaufen B");
        assertThat(seite.getTotalElements()).isEqualTo(4);
    }

    @Test
    void geltendZwischenUndUebernommeneKonten() {
        speichere("Miete", "2026-03-01", null, "4210");
        speichere("Alt", "2024-01-01", "2025-06-01", "4210");
        speichere("Zukunft", "2027-02-01", null, null);

        assertThat(repository.geltendZwischen(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 1)))
                .extracting(FesteKosten::getBezeichnung).containsExactly("Miete");
        assertThat(repository.uebernommeneKonten()).containsExactly("4210");
    }

    @Test
    void versionStartetBeiNull() {
        assertThat(speichere("Miete", "2026-01-01", null, null).getVersion()).isZero();
    }
}
