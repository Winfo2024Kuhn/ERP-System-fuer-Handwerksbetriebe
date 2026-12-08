package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.LohnabrechnungKeinLohn;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

/** Gebündelte Abfragen für „fehlende Lohnabrechnungen“: je eine Abfrage für das ganze Jahr. */
@DataJpaTest(showSql = false)
class LohnabrechnungLueckenRepositoryTest {

    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired LohnabrechnungRepository abrechnungen;
    @Autowired LohnabrechnungKeinLohnRepository keinLohn;
    @Autowired TestEntityManager entityManager;

    @Test
    void mitarbeiterMonateMitBruttoNurImJahrOhneDoppelte() {
        Mitarbeiter max = person("Max", "max-l", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);
        abrechnung(max, 2026, 1, "3000.00");
        abrechnung(max, 2026, 1, "100.00");  // Korrektur im selben Monat
        abrechnung(max, 2026, 2, null);      // ohne Brutto: zählt nicht
        abrechnung(max, 2025, 3, "3000.00"); // anderes Jahr

        assertThat(abrechnungen.mitarbeiterMonateMitBrutto(2026)).containsExactly(new MitarbeiterMonat(max.getId(), 1));
        assertThat(abrechnungen.mitarbeiterMonateMitBrutto(2030)).isEmpty();
    }

    @Test
    void lohnpflichtigSindAktiveMenschenAusserSozialversicherungsfreienGeschaeftsfuehrern() {
        Mitarbeiter max = person("Max", "max-p", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);
        max.setEintrittsdatum(LocalDate.of(2026, 3, 1));
        mitarbeiter.saveAndFlush(max);
        Mitarbeiter erika = person("Erika", "erika-p", Beschaeftigungsart.MINIJOB, true, MitarbeiterArt.MENSCH);
        person("Inhaber", "inhaber-p", Beschaeftigungsart.GF_SV_FREI, true, MitarbeiterArt.MENSCH);
        person("Alt", "alt-p", Beschaeftigungsart.REGULAER, false, MitarbeiterArt.MENSCH);
        person("System", "system-p", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.SYSTEM);

        List<LohnpflichtigePerson> personen = mitarbeiter.findLohnpflichtige();

        assertThat(personen).extracting(LohnpflichtigePerson::id)
                .containsExactlyInAnyOrder(max.getId(), erika.getId());
        assertThat(personen).filteredOn(p -> p.id().equals(max.getId()))
                .extracting(LohnpflichtigePerson::eintrittsdatum).containsExactly(LocalDate.of(2026, 3, 1));
    }

    @Test
    void geschaeftsfuehrerNurMitSozialversicherungspflichtBekommtAbrechnung() {
        Mitarbeiter inhaber = person("Inhaber", "inhaber-r", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);
        inhaber.setIstGeschaeftsfuehrer(true);
        mitarbeiter.saveAndFlush(inhaber);
        Mitarbeiter gfPflichtig = person("Erika", "gf-p", Beschaeftigungsart.GF_SV_PFLICHTIG, true, MitarbeiterArt.MENSCH);
        gfPflichtig.setIstGeschaeftsfuehrer(true);
        mitarbeiter.saveAndFlush(gfPflichtig);
        Mitarbeiter gesell = person("Max", "gesell-r", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);

        assertThat(mitarbeiter.findLohnpflichtige()).extracting(LohnpflichtigePerson::id)
                .containsExactlyInAnyOrder(gfPflichtig.getId(), gesell.getId());
    }

    @Test
    void keinLohnVermerkeJeJahrEindeutigUndLoeschbar() {
        Mitarbeiter max = person("Max", "max-k", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);
        keinLohn.saveAndFlush(new LohnabrechnungKeinLohn(max, 2026, 4));
        keinLohn.saveAndFlush(new LohnabrechnungKeinLohn(max, 2025, 4));

        assertThat(keinLohn.mitarbeiterMonate(2026)).containsExactly(new MitarbeiterMonat(max.getId(), 4));
        assertThat(keinLohn.existsByMitarbeiterIdAndJahrAndMonat(max.getId(), 2026, 4)).isTrue();
        assertThatThrownBy(() -> keinLohn.saveAndFlush(new LohnabrechnungKeinLohn(max, 2026, 4)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void vermerkLoeschenNachMitarbeiterJahrMonat() {
        Mitarbeiter max = person("Max", "max-d", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);
        keinLohn.saveAndFlush(new LohnabrechnungKeinLohn(max, 2026, 4));

        assertThat(keinLohn.deleteByMitarbeiterIdAndJahrAndMonat(max.getId(), 2026, 4)).isEqualTo(1);
        assertThat(keinLohn.deleteByMitarbeiterIdAndJahrAndMonat(max.getId(), 2026, 4)).isZero();
    }

    @Test
    void mitarbeiterLoeschenNimmtVermerkeMit() {
        Mitarbeiter max = person("Max", "max-c", Beschaeftigungsart.REGULAER, true, MitarbeiterArt.MENSCH);
        keinLohn.saveAndFlush(new LohnabrechnungKeinLohn(max, 2026, 4));
        entityManager.clear();

        mitarbeiter.deleteById(max.getId());
        mitarbeiter.flush();
        entityManager.clear();

        assertThat(keinLohn.count()).isZero();
    }

    private Mitarbeiter person(String vorname, String token, Beschaeftigungsart art, boolean aktiv,
            MitarbeiterArt mitarbeiterArt) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        m.setAnmeldeCodeHash(org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeHash.von(token));
        m.setArt(mitarbeiterArt);
        m.setAktiv(aktiv);
        m.setBeschaeftigungsart(art);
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
