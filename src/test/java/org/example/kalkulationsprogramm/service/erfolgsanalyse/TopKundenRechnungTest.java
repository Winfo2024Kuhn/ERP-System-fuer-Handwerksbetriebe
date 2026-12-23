package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Materialkosten;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.dto.Projekt.TopKundeDto;
import org.example.kalkulationsprogramm.service.steuer.ProjektNettopreise;
import org.junit.jupiter.api.Test;

/** Top-Kunden der Erfolgsanalyse: Nettosumme der gestellten Rechnungen je Kunde. */
class TopKundenRechnungTest {

    private static final ProjektNettopreise REGEL = new ProjektNettopreise(Map.of(), new BigDecimal("0.19"));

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
                rechnung(1000.00, projekt, max), rechnung(2000.00, projekt, max)), REGEL);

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
                rechnung(5000.00, laufend, erika), rechnung(400.00, null, max)), REGEL);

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

        List<TopKundeDto> top = TopKundenRechnung.berechne(rechnungen, REGEL);

        assertThat(top).hasSize(10);
        assertThat(top.get(0).getKundenName()).isEqualTo("Kunde 11");
        assertThat(top).extracting(TopKundeDto::getKundenName).doesNotContain("Kunde 12");
    }

    @Test
    void ohneKundeZaehltNicht() {
        assertThat(TopKundenRechnung.berechne(List.of(rechnung(100.00, null, null)), REGEL)).isEmpty();
        assertThat(TopKundenRechnung.berechne(List.of(), REGEL)).isEmpty();
    }

    @Test
    void ergebnisNachkalkulationRechnetStundenMalSatzUndMaterial() {
        Kunde max = kunde(1L, "Max Mustermann");
        Projekt projekt = projekt(10L, max, true, "1190.00");
        ArbeitsgangStundensatz satz = new ArbeitsgangStundensatz();
        satz.setSatz(new BigDecimal("60.00"));
        Zeitbuchung zeit = new Zeitbuchung();
        zeit.setAnzahlInStunden(new BigDecimal("5"));
        zeit.setArbeitsgangStundensatz(satz);
        projekt.setZeitbuchungen(new ArrayList<>(List.of(zeit)));
        Materialkosten material = new Materialkosten();
        material.setBetrag(new BigDecimal("100.00"));
        projekt.setMaterialkosten(new ArrayList<>(List.of(material)));

        TopKundeDto top = TopKundenRechnung.berechne(List.of(rechnung(1000.00, projekt, max)), REGEL).get(0);

        // 1190 brutto Auftragspreis = 1000 netto − 5 h × 60 € − 100 € Material
        assertThat(top.getErgebnisNachkalkulation()).isEqualTo(600.00, offset(0.001));
    }

    @Test
    void ergebnisNimmtDasNettoAusDenDokumentenDesProjekts() {
        Kunde max = kunde(1L, "Max Mustermann");
        Projekt ohneSteuer = projekt(10L, max, true, "1000.00");
        Projekt mitSteuer = projekt(11L, max, true, "1190.00");
        AusgangsGeschaeftsDokument rechnung = new AusgangsGeschaeftsDokument();
        rechnung.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        rechnung.setGebucht(true);
        rechnung.wendeSteuerartAn(Steuerart.KLEINUNTERNEHMER);
        rechnung.setBetragNetto(new BigDecimal("1000.00"));
        rechnung.setBetragBrutto(new BigDecimal("1000.00"));
        ProjektNettopreise preise = new ProjektNettopreise(Map.of(10L, List.of(rechnung)), new BigDecimal("0.19"));

        TopKundeDto top = TopKundenRechnung.berechne(
                List.of(rechnung(1000.00, ohneSteuer, max), rechnung(1000.00, mitSteuer, max)), preise).get(0);

        assertThat(top.getErgebnisNachkalkulation()).isEqualTo(2000.00, offset(0.001));
    }
}
