package org.example.kalkulationsprogramm.service.kundenzahlung;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.KundenabzugArt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ZahlungsabzugTest {

    private static final Nettoanteil MIT_19 = new Nettoanteil(new BigDecimal("1000.00"), new BigDecimal("1190.00"));

    private static ProjektGeschaeftsdokument posten(String prozent) {
        ProjektGeschaeftsdokument posten = new ProjektGeschaeftsdokument();
        posten.setBruttoBetrag(new BigDecimal("1190.00"));
        posten.setRechnungsdatum(LocalDate.of(2027, 1, 2));
        if (prozent != null) {
            posten.setSkontoProzent(new BigDecimal(prozent));
            posten.setSkontoTage(10);
        }
        return posten;
    }

    private static Zahlungsabzug abzug(ProjektGeschaeftsdokument posten, String am, String gezahlt) {
        return Zahlungsabzug.berechne(posten, LocalDate.parse(am), new BigDecimal(gezahlt), MIT_19);
    }

    @Test
    void skontoWirdInNettoUndSteuerGeteilt() {
        assertThat(abzug(posten("2"), "2027-01-11", "1166.20")).isEqualTo(new Zahlungsabzug(new BigDecimal("23.80"),
                new BigDecimal("20.00"), new BigDecimal("3.80"), KundenabzugArt.SKONTO));
    }

    @ParameterizedTest
    @CsvSource({
            "2, 2027-01-12, 1166.20, SKONTO", // letzter Tag zählt mit
            "2, 2027-01-13, 1166.20, NACHLASS", // Kulanz nach Fristende
            "2, 2027-01-11, 1166.19, SKONTO", // ein Cent Rundung
            "2, 2027-01-11, 1166.18, NACHLASS",
            "2, 2027-01-11, 1180.00, SKONTO", // weniger als das Skonto abgezogen
            ", 2027-01-11, 1166.20, NACHLASS" })
    void artDesAbzugs(String prozent, String am, String gezahlt, KundenabzugArt art) {
        assertThat(abzug(posten(prozent), am, gezahlt).art()).isEqualTo(art);
    }

    @ParameterizedTest
    @CsvSource({ "1190.00", "1195.00" })
    void vollOderMehrGezahltIstKeinAbzug(String gezahlt) {
        assertThat(abzug(posten("2"), "2027-01-11", gezahlt)).isEqualTo(Zahlungsabzug.KEINER);
    }

    @Test
    void grundlageIstDerBetragNachGutschriften() {
        ProjektGeschaeftsdokument posten = posten("2");
        posten.setGutgeschrieben(new BigDecimal("190.00"));

        assertThat(abzug(posten, "2027-01-11", "980.00")).satisfies(a -> {
            assertThat(a.brutto()).isEqualByComparingTo("20.00");
            assertThat(a.art()).isEqualTo(KundenabzugArt.SKONTO);
        });
    }

    @Test
    void ohneRechnungsbetragOderDatumGibtEsKeinSkonto() {
        ProjektGeschaeftsdokument ohneBetrag = posten("2");
        ohneBetrag.setBruttoBetrag(null);
        assertThat(abzug(ohneBetrag, "2027-01-11", "5.00")).isEqualTo(Zahlungsabzug.KEINER);

        ProjektGeschaeftsdokument ohneDatum = posten("2");
        ohneDatum.setRechnungsdatum(null);
        assertThat(abzug(ohneDatum, "2027-01-11", "1166.20").art()).isEqualTo(KundenabzugArt.NACHLASS);
    }

    @Test
    void nettoUndSteuerErgebenImmerDenAbzug() {
        Zahlungsabzug a = Zahlungsabzug.berechne(posten(null), LocalDate.of(2027, 1, 11), new BigDecimal("1189.98"), MIT_19);

        assertThat(a.netto().add(a.steuer())).isEqualByComparingTo(a.brutto()).isEqualByComparingTo("0.02");
    }

    @Test
    void ohneUmsatzsteuerIstNettoGleichBrutto() {
        Zahlungsabzug a = Zahlungsabzug.berechne(posten("2"), LocalDate.of(2027, 1, 11), new BigDecimal("1166.20"),
                Nettoanteil.OHNE_STEUER);

        assertThat(a.netto()).isEqualByComparingTo("23.80");
        assertThat(a.steuer()).isEqualByComparingTo("0");
    }
}
