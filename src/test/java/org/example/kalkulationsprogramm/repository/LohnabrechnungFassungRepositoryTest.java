package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungFassung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

/** Fassungen und „schon vorhanden“ in der Datenbank. Dummy-Daten: Max Mustermann, Erika Musterfrau. */
@DataJpaTest(showSql = false)
class LohnabrechnungFassungRepositoryTest {

    @Autowired LohnabrechnungFassungRepository fassungRepository;
    @Autowired LohnabrechnungRepository lohnabrechnungRepository;
    @Autowired TestEntityManager em;

    @Test
    void fassungenNeuesteZuerstUndGezaehltJeAbrechnung() {
        Mitarbeiter max = person("Max", "Mustermann");
        Lohnabrechnung oktober = abrechnung(max, 10, new BigDecimal("1000.00"));
        Lohnabrechnung november = abrechnung(max, 11, new BigDecimal("1100.00"));
        LohnabrechnungFassung alt = fassung(oktober, LocalDateTime.of(2026, 11, 1, 8, 0));
        LohnabrechnungFassung neu = fassung(oktober, LocalDateTime.of(2026, 11, 20, 10, 30));

        assertThat(fassungRepository.findByLohnabrechnungIdOrderByErsetztAmDescIdDesc(oktober.getId()))
                .extracting(LohnabrechnungFassung::getId).containsExactly(neu.getId(), alt.getId());
        assertThat(fassungRepository.countByLohnabrechnungId(oktober.getId())).isEqualTo(2);
        List<Object[]> anzahl = fassungRepository.anzahlJeAbrechnung(List.of(oktober.getId(), november.getId()));
        assertThat(anzahl).singleElement().satisfies(z -> {
            assertThat(z[0]).isEqualTo(oktober.getId());
            assertThat(((Number) z[1]).intValue()).isEqualTo(2);
        });
    }

    @Test
    void mitarbeiterMitBruttoImMonat() {
        Mitarbeiter max = person("Max", "Mustermann");
        Mitarbeiter erika = person("Erika", "Musterfrau");
        abrechnung(max, 11, new BigDecimal("2879.80"));
        abrechnung(erika, 11, null);
        abrechnung(erika, 10, new BigDecimal("603.00"));

        assertThat(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(2026, 11, List.of(max.getId(), erika.getId())))
                .containsExactly(max.getId());
        assertThat(lohnabrechnungRepository.mitarbeiterIdsMitBrutto(2026, 10, List.of(max.getId())))
                .isEmpty();
    }

    private Mitarbeiter person(String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        return em.persistFlushFind(m);
    }

    private Lohnabrechnung abrechnung(Mitarbeiter m, int monat, BigDecimal brutto) {
        Lohnabrechnung l = new Lohnabrechnung();
        l.setMitarbeiter(m);
        l.setJahr(2026);
        l.setMonat(monat);
        l.setBruttolohn(brutto);
        l.setStatus(LohnabrechnungStatus.VON_HAND);
        l.setImportDatum(LocalDateTime.of(2026, 11, 1, 8, 0));
        return em.persistAndFlush(l);
    }

    private LohnabrechnungFassung fassung(Lohnabrechnung l, LocalDateTime ersetztAm) {
        LohnabrechnungFassung f = new LohnabrechnungFassung();
        f.setLohnabrechnung(l);
        f.setBruttolohn(l.getBruttolohn());
        f.setErsetztAm(ersetztAm);
        f.setErsetztVon("Erika Musterfrau");
        return em.persistAndFlush(f);
    }
}
