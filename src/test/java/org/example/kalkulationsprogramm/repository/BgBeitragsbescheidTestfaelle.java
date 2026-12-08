package org.example.kalkulationsprogramm.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.domain.BgBeitragsbescheidFassung;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

/**
 * Abfragen für den BG-Beitrag laut Bescheid: Jahresliste (Vereinigung, Sortierung und Seitenschnitt in
 * der Datenbank), Lohnsumme je Jahr, Fassungen seitenweise und gezählt. Dieselben Fälle laufen auf H2
 * ({@link BgBeitragsbescheidRepositoryTest}) und gegen echtes PostgreSQL
 * ({@link DatenbankKompatibilitaetBgBeitragsbescheidTest}). Jahre ab 2090, damit andere Testdaten in der
 * PostgreSQL-Wegwerfdatenbank nicht stören.
 */
@Transactional
abstract class BgBeitragsbescheidTestfaelle {

    private static final int VORJAHR = 2099;
    private static final int LAUFEND = 2100;

    @Autowired BgBeitragsbescheidRepository bescheide;
    @Autowired BgBeitragsbescheidFassungRepository fassungen;
    @Autowired LohnabrechnungRepository lohnabrechnungen;
    @Autowired MitarbeiterRepository mitarbeiter;
    @Autowired EntityManager em;

    @Test
    void jahreSeitenweiseNeuesteZuerst() {
        long vorher = bescheide.anzahlJahre(VORJAHR, LAUFEND);
        Mitarbeiter max = person();
        bescheid(2095, "1000.00", "50000.00");
        abrechnung(max, 2094, "3000.00");
        abrechnung(max, 2094, "1000.00");
        abrechnung(max, 2093, "0.00");
        bescheid(2092, "800.00", "40000.00");
        abrechnung(max, 2092, "2500.00");
        em.flush();

        assertThat(bescheide.anzahlJahre(VORJAHR, LAUFEND)).isEqualTo(vorher + 3);
        assertThat(bescheide.jahreSeite(VORJAHR, LAUFEND, 3, 0)).containsExactly(2100, 2099, 2095);
        assertThat(bescheide.jahreSeite(VORJAHR, LAUFEND, 3, 3)).startsWith(2094, 2092).doesNotContain(2093);
        assertThat(bescheide.jahreSeite(VORJAHR, LAUFEND, 1, 1)).containsExactly(2099);
    }

    @Test
    void vorjahrUndLaufendesJahrAuchOhneDaten() {
        assertThat(bescheide.jahreSeite(VORJAHR, LAUFEND, 2, 0)).containsExactly(2100, 2099);
        assertThat(bescheide.anzahlJahre(VORJAHR, LAUFEND)).isGreaterThanOrEqualTo(2);
    }

    @Test
    void lohnsummeJeJahrInEinerAbfrage() {
        Mitarbeiter max = person();
        abrechnung(max, 2094, "3000.00");
        abrechnung(max, 2094, "1000.50");
        abrechnung(max, 2092, "2500.00");
        abrechnung(max, 2091, null);
        em.flush();

        List<LohnsummeJeJahr> summen = lohnabrechnungen.bruttoSummeJeJahr(List.of(2094, 2092, 2091, 2090));

        assertThat(summen).hasSize(2);
        assertThat(summen).filteredOn(s -> s.jahr() == 2094).singleElement()
                .satisfies(s -> assertThat(s.bruttoSumme()).isEqualByComparingTo("4000.50"));
        assertThat(summen).filteredOn(s -> s.jahr() == 2092).singleElement()
                .satisfies(s -> assertThat(s.bruttoSumme()).isEqualByComparingTo("2500.00"));
    }

    @Test
    void werteUndBescheideDerSeite() {
        bescheid(2095, "1000.00", "50000.00");
        bescheid(2092, "800.00", "40000.00");
        em.flush();

        assertThat(bescheide.alleWerte()).extracting(BgBescheidWerte::jahr).contains(2092, 2095);
        assertThat(bescheide.findByJahr(2095)).hasValueSatisfying(b ->
                assertThat(b.getBeitrag()).isEqualByComparingTo("1000.00"));
        assertThat(bescheide.findByJahrIn(List.of(2095, 2094))).extracting(BgBeitragsbescheid::getJahr)
                .containsExactly(2095);
    }

    @Test
    void fassungenNeuesteZuerstSeitenweiseUndGezaehlt() {
        BgBeitragsbescheid b = bescheid(2095, "1000.00", "50000.00");
        BgBeitragsbescheid andere = bescheid(2092, "800.00", "40000.00");
        BgBeitragsbescheidFassung alt = fassung(b, LocalDateTime.of(2096, 1, 1, 8, 0));
        BgBeitragsbescheidFassung neu = fassung(b, LocalDateTime.of(2096, 6, 1, 8, 0));
        BgBeitragsbescheidFassung gleichzeitig = fassung(b, LocalDateTime.of(2096, 6, 1, 8, 0));
        em.flush();

        Page<BgBeitragsbescheidFassung> erste = fassungen.seite(b.getId(), PageRequest.of(0, 2));
        Page<BgBeitragsbescheidFassung> zweite = fassungen.seite(b.getId(), PageRequest.of(1, 2));

        assertThat(erste.getTotalElements()).isEqualTo(3);
        assertThat(erste.getContent()).extracting(BgBeitragsbescheidFassung::getId)
                .containsExactly(gleichzeitig.getId(), neu.getId());
        assertThat(zweite.getContent()).extracting(BgBeitragsbescheidFassung::getId).containsExactly(alt.getId());
        List<Object[]> anzahl = fassungen.anzahlJeBescheid(List.of(b.getId(), andere.getId()));
        assertThat(anzahl).hasSize(1);
        assertThat(anzahl.get(0)[0]).isEqualTo(b.getId());
        assertThat(((Number) anzahl.get(0)[1]).longValue()).isEqualTo(3);
    }

    private Mitarbeiter person() {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAnmeldeCodeHash(org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodeHash.von("bg-" + System.nanoTime()));
        m.setArt(MitarbeiterArt.MENSCH);
        m.setAktiv(true);
        return mitarbeiter.saveAndFlush(m);
    }

    private void abrechnung(Mitarbeiter m, int jahr, String brutto) {
        Lohnabrechnung l = new Lohnabrechnung();
        l.setMitarbeiter(m);
        l.setJahr(jahr);
        l.setMonat(1);
        l.setGespeicherterDateiname("bg-" + jahr + "-" + System.nanoTime() + ".pdf");
        l.setBruttolohn(brutto == null ? null : new BigDecimal(brutto));
        l.setImportDatum(LocalDateTime.of(2026, 10, 1, 8, 0));
        lohnabrechnungen.save(l);
    }

    private BgBeitragsbescheid bescheid(int jahr, String beitrag, String lohnsumme) {
        BgBeitragsbescheid b = new BgBeitragsbescheid();
        b.setJahr(jahr);
        b.setBeitrag(new BigDecimal(beitrag));
        b.setLohnsumme(new BigDecimal(lohnsumme));
        b.setEingetragenAm(LocalDateTime.of(2096, 1, 1, 8, 0));
        b.setGeaendertAm(LocalDateTime.of(2096, 1, 1, 8, 0));
        return bescheide.save(b);
    }

    private BgBeitragsbescheidFassung fassung(BgBeitragsbescheid b, LocalDateTime ersetztAm) {
        BgBeitragsbescheidFassung f = new BgBeitragsbescheidFassung();
        f.setBescheid(b);
        f.setJahr(b.getJahr());
        f.setBeitrag(b.getBeitrag());
        f.setLohnsumme(b.getLohnsumme());
        f.setErsetztAm(ersetztAm);
        return fassungen.save(f);
    }
}
