package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.anteil;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.handeintrag;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.lagerartikel;
import static org.example.kalkulationsprogramm.service.nachkalkulation.NachkalkulationTestDaten.zeit;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.TopKundeDto;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektErgebnis;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektErgebnisRechnung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Top-Kunden der Erfolgsanalyse: Nettosumme der gestellten Rechnungen je Kunde. */
class TopKundenRechnungTest {

    private static final Function<Collection<Projekt>, Map<Long, ProjektErgebnis>> OHNE_KOSTEN = projekte -> Map.of();

    private static Kunde kunde(long id, String name) {
        Kunde kunde = new Kunde();
        kunde.setId(id);
        kunde.setName(name);
        return kunde;
    }

    private static Projekt projekt(long id, Kunde kunde, boolean abgeschlossen, String brutto) {
        Projekt projekt = new Projekt();
        projekt.setId(id);
        projekt.setKundenId(kunde);
        projekt.setAbgeschlossen(abgeschlossen);
        projekt.setBruttoPreis(new BigDecimal(brutto));
        return projekt;
    }

    private static UmsatzRechnung rechnung(double netto, Projekt projekt, Kunde kunde) {
        return new UmsatzRechnung(LocalDate.of(2026, 3, 15), netto, projekt, kunde);
    }

    @Test
    void summiertNettoJeKundeUndZaehltProjekteEinmal() {
        Kunde max = kunde(1L, "Max Mustermann");
        Projekt projekt = projekt(10L, max, true, "1190.00");

        List<TopKundeDto> top = TopKundenRechnung.berechne(List.of(
                rechnung(1000.00, projekt, max), rechnung(2000.00, projekt, max)), OHNE_KOSTEN);

        assertThat(top).hasSize(1);
        assertThat(top.get(0).getUmsatzNetto()).isEqualTo(3000.00, offset(0.001));
        assertThat(top.get(0).getProjektAnzahl()).isEqualTo(1);
        assertThat(top.get(0).getKundenName()).isEqualTo("Max Mustermann");
    }

    @Test
    void laufendeProjekteZaehlenNichtRechnungenOhneProjektSchon() {
        Kunde max = kunde(1L, "Max Mustermann");
        Kunde erika = kunde(2L, "Erika Musterfrau");
        Projekt laufend = projekt(20L, erika, false, "5950.00");

        List<TopKundeDto> top = TopKundenRechnung.berechne(List.of(
                rechnung(5000.00, laufend, erika), rechnung(400.00, null, max)), OHNE_KOSTEN);

        assertThat(top).extracting(TopKundeDto::getKundenName).containsExactly("Max Mustermann");
        assertThat(top.get(0).getUmsatzNetto()).isEqualTo(400.00, offset(0.001));
        assertThat(top.get(0).getProjektAnzahl()).isZero();
    }

    @Test
    void gutschriftMindertUndSortiertNachNettoHoechstensZehn() {
        List<UmsatzRechnung> rechnungen = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            rechnungen.add(rechnung(i * 100.0, null, kunde(i, "Kunde " + i)));
        }
        Kunde zwoelf = rechnungen.get(11).kunde();
        rechnungen.add(rechnung(-1150.00, null, zwoelf));

        List<TopKundeDto> top = TopKundenRechnung.berechne(rechnungen, OHNE_KOSTEN);

        assertThat(top).hasSize(10);
        assertThat(top.get(0).getKundenName()).isEqualTo("Kunde 11");
        assertThat(top).extracting(TopKundeDto::getKundenName).doesNotContain("Kunde 12");
    }

    @Test
    void ohneKundeZaehltNicht() {
        assertThat(TopKundenRechnung.berechne(List.of(rechnung(100.00, null, null)), OHNE_KOSTEN)).isEmpty();
        assertThat(TopKundenRechnung.berechne(List.of(), OHNE_KOSTEN)).isEmpty();
    }

    @Test
    @DisplayName("Top-Kunde und Projekt zeigen dasselbe Ergebnis, mit Handeintrag, Lagerware, Lieferantenrechnung und Skonto")
    void ergebnisIstDasDesProjekts() {
        Kunde max = kunde(1L, "Max Mustermann");
        Projekt projekt = projekt(10L, max, true, "1190.00");
        projekt.setZeitbuchungen(List.of(zeit("5", "60.00")));
        projekt.setMaterialkosten(List.of(handeintrag("100.00")));
        ProjektErgebnis amProjekt = ProjektErgebnisRechnung.berechne(projekt, new BigDecimal("1000.00"),
                List.of(lagerartikel(4, "2.50")), List.of(anteil(10, 7, 50, "119.00", "200.00")), new BigDecimal("20.00"));

        TopKundeDto top = TopKundenRechnung.berechne(
                List.of(rechnung(600.00, projekt, max), rechnung(400.00, projekt, max)),
                projekte -> Map.of(10L, amProjekt)).get(0);

        // 1000 netto − 5 h × 60 € − 100 € Handeintrag − 4 × 2,50 € Lager − 50 % von 200 € netto − 20 € Skonto
        assertThat(top.getErgebnisNachkalkulation()).isEqualTo(470.00);
        assertThat(top.getErgebnisNachkalkulation()).isEqualTo(amProjekt.ergebnis().doubleValue());
    }

    @Test
    void ergebnisSummiertCentgenauUeberDieProjekteDesKunden() {
        Kunde max = kunde(1L, "Max Mustermann");
        Projekt eins = projekt(10L, max, true, "0");
        Projekt zwei = projekt(11L, max, true, "0");
        Projekt ohneWert = projekt(12L, max, true, "0");

        TopKundeDto top = TopKundenRechnung.berechne(
                List.of(rechnung(1, eins, max), rechnung(1, zwei, max), rechnung(1, ohneWert, max)),
                projekte -> Map.of(10L, ergebnis("0.10"), 11L, ergebnis("0.20"))).get(0);

        assertThat(top.getErgebnisNachkalkulation()).isEqualTo(0.30);
        assertThat(top.getProjektAnzahl()).isEqualTo(3);
    }

    @Test
    void nachkalkuliertNurDieProjekteDerAngezeigtenKundenInEinemAufruf() {
        List<UmsatzRechnung> rechnungen = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            Kunde kunde = kunde(i, "Kunde " + i);
            rechnungen.add(rechnung(i * 100.0, projekt(i, kunde, true, "0"), kunde));
        }
        List<List<Long>> aufrufe = new ArrayList<>();

        TopKundenRechnung.berechne(rechnungen, projekte -> {
            aufrufe.add(projekte.stream().map(Projekt::getId).toList());
            return Map.of();
        });

        assertThat(aufrufe).singleElement().satisfies(ids -> assertThat(ids).hasSize(10).doesNotContain(1L, 2L));
    }

    private static ProjektErgebnis ergebnis(String betrag) {
        return new ProjektErgebnis(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal(betrag));
    }
}
