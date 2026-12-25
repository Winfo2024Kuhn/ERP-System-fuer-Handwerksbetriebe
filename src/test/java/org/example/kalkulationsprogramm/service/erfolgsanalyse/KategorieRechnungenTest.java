package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.domain.Verrechnungseinheit;
import org.example.kalkulationsprogramm.dto.Projekt.KategorieUmsatzVergleichDto;
import org.example.kalkulationsprogramm.dto.Projekt.OrtHeatmapDto;
import org.junit.jupiter.api.Test;

/**
 * Kategorien (Projektanzahl) und Orte der Erfolgsanalyse: aus den gestellten Rechnungen, nur Rechnungen mit
 * Projekt.
 */
class KategorieRechnungenTest {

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
