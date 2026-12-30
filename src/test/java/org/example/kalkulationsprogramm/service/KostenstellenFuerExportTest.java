package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.junit.jupiter.api.Test;

class KostenstellenFuerExportTest {

    @Test
    void kostenstelleKommtVomLieferantenDokument_projekteBleibenDraussen_hoechstensDerBelegbetrag() {
        Beleg beleg = beleg();
        LieferantDokument dokument = new LieferantDokument();
        dokument.getProjektAnteile().add(anteil(1L, "Fuhrpark", "60.00"));
        dokument.getProjektAnteile().add(anteil(2L, "Werkstatt", "90.00"));
        LieferantDokumentProjektAnteil projekt = anteil(3L, null, "10.00");
        projekt.setProjekt(new Projekt());
        dokument.getProjektAnteile().add(projekt);

        var aufteilung = KostenstellenFuerExport.aufteilung(List.of(beleg), List.of(), Map.of(5L, dokument)).get(5L);

        assertThat(aufteilung).extracting(BelegKostenstellenAnteil::getBerechneterBetrag)
                .containsExactly(new BigDecimal("60.00"), new BigDecimal("40.00"));
        assertThat(KostenstellenFuerExport.namen(beleg, aufteilung)).isEqualTo("Fuhrpark, Werkstatt");
    }

    /** Anteile einer Gutschrift sind negativ; der Export rechnet mit dem Betrag ohne Vorzeichen, sonst bräche er ab. */
    @Test
    void anteileEinerGutschriftKommenOhneMinusAn() {
        Beleg beleg = beleg();
        beleg.setBetragNetto(new BigDecimal("-100.00"));
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.GUTSCHRIFT);
        dokument.getProjektAnteile().add(anteil(1L, "Fuhrpark", "-60.00"));
        dokument.getProjektAnteile().add(anteil(2L, "Werkstatt", "-50.00"));

        assertThat(KostenstellenFuerExport.aufteilung(List.of(beleg), List.of(), Map.of(5L, dokument)).get(5L))
                .extracting(BelegKostenstellenAnteil::getBerechneterBetrag)
                .containsExactly(new BigDecimal("60.00"), new BigDecimal("40.00"));
    }

    @Test
    void zuordnungAmBelegGehtVor() {
        Beleg beleg = beleg();
        beleg.setKostenstelle(kostenstelle("Büro"));
        LieferantDokument dokument = new LieferantDokument();
        dokument.getProjektAnteile().add(anteil(1L, "Fuhrpark", "60.00"));

        assertThat(KostenstellenFuerExport.aufteilung(List.of(beleg), List.of(), Map.of(5L, dokument))).isEmpty();
        assertThat(KostenstellenFuerExport.namen(beleg, List.of())).isEqualTo("Büro");
    }

    @Test
    void ohneZuordnung_bleibtLeer() {
        Beleg beleg = beleg();

        assertThat(KostenstellenFuerExport.aufteilung(List.of(beleg), List.of(), Map.of())).isEmpty();
        assertThat(KostenstellenFuerExport.namen(beleg, List.of())).isEmpty();
    }

    private static Beleg beleg() {
        Beleg b = new Beleg();
        b.setId(5L);
        b.setBetragNetto(new BigDecimal("100.00"));
        return b;
    }

    private static Kostenstelle kostenstelle(String name) {
        Kostenstelle k = new Kostenstelle();
        k.setBezeichnung(name);
        return k;
    }

    private static LieferantDokumentProjektAnteil anteil(Long id, String name, String betrag) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setId(id);
        a.setKostenstelle(name == null ? null : kostenstelle(name));
        a.setBerechneterBetrag(new BigDecimal(betrag));
        return a;
    }
}
