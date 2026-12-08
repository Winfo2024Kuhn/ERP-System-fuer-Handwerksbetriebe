package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Krankenkasse;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

/** Aggregat für die Erfolgsanalyse: Summe Brutto je Monat und SV-Gruppe, eine Abfrage je Jahr. */
@DataJpaTest(showSql = false)
class LohnabrechnungSummeJeMonatTest {

    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired LohnabrechnungRepository abrechnungen;
    @Autowired TestEntityManager entityManager;

    @Test
    void summeJeMonatUndSvGruppeNurMitBruttoUndNurImJahr() {
        Krankenkasse kasse = new Krankenkasse();
        kasse.setName("Muster-BKK");
        kasse.setZusatzbeitragProzent(new BigDecimal("1.70"));
        entityManager.persistAndFlush(kasse);
        Mitarbeiter max = person("Max", "max-monat", Beschaeftigungsart.REGULAER, kasse);
        Mitarbeiter erika = person("Erika", "erika-monat", Beschaeftigungsart.MINIJOB, null);
        abrechnung(max, 2026, 3, "3000.00");
        abrechnung(max, 2026, 3, "200.00");   // Korrektur im selben Monat: wird addiert
        abrechnung(max, 2026, 4, "3000.00");
        abrechnung(erika, 2026, 3, "500.00"); // ohne Krankenkasse
        abrechnung(erika, 2026, 5, null);     // ohne Brutto: zählt nicht
        abrechnung(max, 2025, 3, "9999.00");  // anderes Jahr

        List<LohnsummeJeMonat> zeilen = abrechnungen.summeBruttoJeMonatUndSvGruppe(2026);

        assertThat(zeilen).hasSize(3);
        LohnsummeJeMonat maxMaerz = finde(zeilen, 3, Beschaeftigungsart.REGULAER);
        assertThat(maxMaerz.bruttoSumme()).isEqualByComparingTo("3200.00");
        assertThat(maxMaerz.kkZusatzbeitragProzent()).isEqualByComparingTo("1.70");
        assertThat(finde(zeilen, 4, Beschaeftigungsart.REGULAER).bruttoSumme()).isEqualByComparingTo("3000.00");
        LohnsummeJeMonat erikaMaerz = finde(zeilen, 3, Beschaeftigungsart.MINIJOB);
        assertThat(erikaMaerz.bruttoSumme()).isEqualByComparingTo("500.00");
        assertThat(erikaMaerz.kkZusatzbeitragProzent()).isNull();
        assertThat(zeilen).noneMatch(z -> z.monat() == 5);
        assertThat(abrechnungen.summeBruttoJeMonatUndSvGruppe(2030)).isEmpty();
    }

    private static LohnsummeJeMonat finde(List<LohnsummeJeMonat> zeilen, int monat, Beschaeftigungsart art) {
        return zeilen.stream().filter(z -> z.monat() == monat && z.beschaeftigungsart() == art)
                .findFirst().orElseThrow();
    }

    private Mitarbeiter person(String vorname, String token, Beschaeftigungsart art, Krankenkasse kasse) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        m.setAnmeldeCodeHash(org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeHash.von(token));
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        m.setBeschaeftigungsart(art);
        m.setKrankenkasse(kasse);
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
