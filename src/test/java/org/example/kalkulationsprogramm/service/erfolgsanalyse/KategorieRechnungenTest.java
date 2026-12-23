package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.dto.Projekt.KategoriePerformanceDto;
import org.example.kalkulationsprogramm.dto.Projekt.KategorieUmsatzVergleichDto;
import org.example.kalkulationsprogramm.dto.Projekt.OrtHeatmapDto;
import org.example.kalkulationsprogramm.service.steuer.ProjektNettopreise;
import org.junit.jupiter.api.Test;

/**
 * Kategorien (Projektanzahl), Kategorie-Performance und Orte der Erfolgsanalyse: netto aus den gestellten
 * Rechnungen, nur Rechnungen mit Projekt.
 */
class KategorieRechnungenTest {

    private static final ProjektNettopreise REGEL = new ProjektNettopreise(Map.of(), new BigDecimal("0.19"));

    private static final Produktkategorie GELAENDER = kategorie("Geländer", null);
    private static final Produktkategorie TREPPEN = kategorie("Treppen", null);

    private static Produktkategorie kategorie(String name, Produktkategorie oben) {
        Produktkategorie k = new Produktkategorie();
        k.setBezeichnung(name);
        k.setUebergeordneteKategorie(oben);
        k.setVerrechnungseinheit(Verrechnungseinheit.LAUFENDE_METER);
        return k;
    }

    private static Projekt projekt(long id, String ort, String plz, Produktkategorie... kategorien) {
        Kunde kunde = new Kunde();
        kunde.setId(id);
        kunde.setName("Max Mustermann");
        kunde.setOrt(ort);
        kunde.setPlz(plz);
        Projekt projekt = new Projekt();
        projekt.setId(id);
        projekt.setKundenId(kunde);
        projekt.setBruttoPreis(new BigDecimal("1190.00"));
        List<ProjektProduktkategorie> zuordnungen = new ArrayList<>();
        for (Produktkategorie k : kategorien) {
            ProjektProduktkategorie ppk = new ProjektProduktkategorie();
            ppk.setProjekt(projekt);
            ppk.setProduktkategorie(k);
            zuordnungen.add(ppk);
        }
        projekt.setProjektProduktkategorien(zuordnungen);
        return projekt;
    }

    private static UmsatzRechnung rechnung(double netto, Projekt projekt) {
        return new UmsatzRechnung(LocalDate.of(2026, 3, 10), netto, projekt,
                projekt == null ? null : projekt.getKundenId());
    }

    @Test
    void kategorieAnzahlZaehltProjekteJeOberkategorieEinmal() {
        Produktkategorie handlauf = kategorie("Handlauf", GELAENDER);
        Projekt eins = projekt(1L, "Würzburg", "97070", handlauf, GELAENDER);
        Projekt zwei = projekt(2L, "Würzburg", "97070", TREPPEN);
        Projekt vorjahr = projekt(3L, "Würzburg", "97070", GELAENDER);

        List<KategorieUmsatzVergleichDto> ergebnis = KategorieAnzahlRechnung.berechne(
                List.of(rechnung(100, eins), rechnung(50, eins), rechnung(70, zwei), rechnung(10, null)),
                List.of(rechnung(30, vorjahr)));

        assertThat(ergebnis).extracting(KategorieUmsatzVergleichDto::getKategorie)
                .containsExactly("Geländer", "Treppen");
        assertThat(ergebnis.get(0).getDiesesJahr()).isEqualTo(1);
        assertThat(ergebnis.get(0).getLetztesJahr()).isEqualTo(1);
        assertThat(ergebnis.get(0).getVerrechnungseinheit()).isNotBlank();
        assertThat(ergebnis.get(1).getDiesesJahr()).isEqualTo(1);
        assertThat(ergebnis.get(1).getLetztesJahr()).isZero();
    }

    @Test
    void kategoriePerformanceSummiertNettoUndZaehltProjekteEinmal() {
        Projekt eins = projekt(1L, "Würzburg", "97070", kategorie("Handlauf", GELAENDER));
        Projekt ohneKategorie = projekt(2L, "Würzburg", "97070");
        Projekt vorjahr = projekt(3L, "Würzburg", "97070", GELAENDER);

        List<KategoriePerformanceDto> ergebnis = KategoriePerformanceRechnung.berechne(
                List.of(rechnung(1000, eins), rechnung(-200, eins), rechnung(500, ohneKategorie),
                        rechnung(99, null)),
                List.of(rechnung(700, vorjahr)), REGEL);

        KategoriePerformanceDto gelaender = ergebnis.stream()
                .filter(k -> k.getKategorieName().equals("Geländer")).findFirst().orElseThrow();
        assertThat(gelaender.getUmsatz()).isEqualTo(800.00, offset(0.001));
        assertThat(gelaender.getStueckzahl()).isEqualTo(1);
        // Auftragspreis 1190 brutto = 1000 netto, ohne Stunden und Material
        assertThat(gelaender.getGewinn()).isEqualTo(1000.00, offset(0.001));
        assertThat(gelaender.getUmsatzVorjahr()).isEqualTo(700.00, offset(0.001));
        assertThat(gelaender.getStueckzahlVorjahr()).isEqualTo(1);
        assertThat(ergebnis).extracting(KategoriePerformanceDto::getKategorieName)
                .containsExactly("Geländer", "Ohne Kategorie");
        assertThat(KategoriePerformanceRechnung.berechne(List.of(), List.of(), REGEL)).isEmpty();
    }

    @Test
    void ortHeatmapSummiertNettoJeOrtUndSortiertNachProjekten() {
        Projekt eins = projekt(1L, " Würzburg ", "97070");
        Projekt zwei = projekt(2L, "würzburg", "97070");
        Projekt drei = projekt(3L, "Kitzingen", "97318");
        Projekt ohneOrt = projekt(4L, " ", null);

        List<OrtHeatmapDto> ergebnis = OrtHeatmapRechnung.berechne(List.of(rechnung(1000, eins),
                rechnung(-100, eins), rechnung(500, zwei), rechnung(300, drei), rechnung(50, ohneOrt),
                rechnung(999, null)));

        assertThat(ergebnis).extracting(OrtHeatmapDto::getOrt)
                .containsExactly("Würzburg", "Kitzingen", "Unbekannter Ort");
        OrtHeatmapDto wuerzburg = ergebnis.get(0);
        assertThat(wuerzburg.getProjekte()).isEqualTo(2);
        assertThat(wuerzburg.getUmsatz()).isEqualTo(1400.00, offset(0.001));
        assertThat(wuerzburg.getAnteil()).isEqualTo(0.5, offset(0.001));
        assertThat(ergebnis.get(2).getPlz()).isEmpty();
        assertThat(OrtHeatmapRechnung.berechne(List.of())).isEmpty();
    }
}
