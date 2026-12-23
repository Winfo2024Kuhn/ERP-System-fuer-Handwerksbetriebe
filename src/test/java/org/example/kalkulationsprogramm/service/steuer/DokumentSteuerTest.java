package org.example.kalkulationsprogramm.service.steuer;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsDokumentStand;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Steuerart und wirklich gespeicherter Satz eines Dokuments, auch für Altbestand (Issue #486). */
class DokumentSteuerTest {

    private static AusgangsGeschaeftsDokument dokument(Steuerart art, String satz) {
        AusgangsGeschaeftsDokument dok = new AusgangsGeschaeftsDokument();
        dok.setSteuerart(art);
        dok.setMwstSatz(satz == null ? null : new BigDecimal(satz));
        return dok;
    }

    @ParameterizedTest
    @CsvSource({"0.1900,19,'19'", "0.1600,16,'16'", "0.1353,13.53,'13,53'", "0.0700,7,'7'", "0.0000,0,'0'", "0.1,10,'10'"})
    void gespeicherterSatzZaehltAuchImAltbestand(String gespeichert, String prozent, String gedruckt) {
        DokumentSteuer steuer = DokumentSteuer.aus(dokument(Steuerart.REGEL, gespeichert));

        assertThat(steuer.steuerart()).isEqualTo(Steuerart.REGEL);
        assertThat(steuer.satz()).isEqualByComparingTo(gespeichert);
        assertThat(steuer.prozent()).isEqualTo(new BigDecimal(prozent));
        assertThat(steuer.prozentText()).isEqualTo(gedruckt);
        assertThat(steuer.weistSteuerAus()).isTrue();
        assertThat(steuer.hinweis()).isNull();
    }

    @Test
    void ohneGespeichertenSatzGiltDerVorgaenger_sonstDieSteuerart() {
        AusgangsGeschaeftsDokument ohne = dokument(Steuerart.REGEL, null);
        assertThat(DokumentSteuer.aus(ohne).satz()).isEqualByComparingTo("0.19");

        ohne.setVorgaenger(dokument(Steuerart.REGEL, "0.16"));
        assertThat(DokumentSteuer.aus(ohne).satz()).isEqualByComparingTo("0.16");

        AusgangsGeschaeftsDokument klein = dokument(Steuerart.KLEINUNTERNEHMER, null);
        klein.setVorgaenger(dokument(Steuerart.REGEL, "0.19"));
        assertThat(DokumentSteuer.aus(klein).satz()).isEqualByComparingTo("0");
    }

    @Test
    void kleinunternehmerHatNieEinenSatz() {
        DokumentSteuer steuer = new DokumentSteuer(Steuerart.KLEINUNTERNEHMER, new BigDecimal("0.19"));

        assertThat(steuer.satz()).isEqualByComparingTo("0");
        assertThat(steuer.weistSteuerAus()).isFalse();
        assertThat(steuer.hinweis()).contains("§ 19 UStG");
    }

    @Test
    void standBringtSeinenEigenenSatzMit() {
        AusgangsDokumentStand stand = new AusgangsDokumentStand();
        stand.setSteuerart(Steuerart.REGEL);
        stand.setMwstSatz(new BigDecimal("0.16"));
        assertThat(DokumentSteuer.aus(stand).satz()).isEqualByComparingTo("0.16");

        stand.setMwstSatz(null);
        assertThat(DokumentSteuer.aus(stand).satz()).isEqualByComparingTo("0.19");
    }

    @Test
    void nachDemVersandUmgestellt_zaehltDerAngenommeneSatz() {
        DokumentSteuer steuer = DokumentSteuer.angenommen(null, new BigDecimal("0.1900"),
                dokument(Steuerart.KLEINUNTERNEHMER, "0"));

        assertThat(steuer).isEqualTo(new DokumentSteuer(Steuerart.REGEL, new BigDecimal("0.1900")));
    }

    @Test
    void angenommenMitNullProzent_dokumentEntscheidetUeberDenGrund() {
        BigDecimal nullProzent = new BigDecimal("0.0000");
        assertThat(DokumentSteuer.angenommen(null, nullProzent, null).steuerart()).isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(DokumentSteuer.angenommen(null, nullProzent, dokument(Steuerart.REGEL, "0.00")).steuerart())
                .isEqualTo(Steuerart.REGEL);
    }

    @Test
    void eingefroreneSteuerartGewinnt_auchNachDemUmstellen() {
        BigDecimal nullProzent = new BigDecimal("0.0000");
        assertThat(DokumentSteuer.angenommen(Steuerart.BAULEISTUNG_13B, nullProzent, null).steuerart())
                .isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(DokumentSteuer.angenommen(Steuerart.BAULEISTUNG_13B, nullProzent,
                dokument(Steuerart.KLEINUNTERNEHMER, "0")).steuerart()).isEqualTo(Steuerart.BAULEISTUNG_13B);
        assertThat(DokumentSteuer.angenommen(Steuerart.REGEL, new BigDecimal("0.1600"),
                dokument(Steuerart.BAULEISTUNG_13B, "0")))
                .isEqualTo(new DokumentSteuer(Steuerart.REGEL, new BigDecimal("0.1600")));
    }

    @Test
    void altFreigabeMitNullProzentOhneDokumentBleibtKleinunternehmer() {
        // Eine § 13b-Freigabe trägt immer ihre Steuerart; ohne Angabe kann es nur § 19 gewesen sein
        assertThat(DokumentSteuer.angenommen(null, new BigDecimal("0.0000"), null).steuerart())
                .isEqualTo(Steuerart.KLEINUNTERNEHMER);
        assertThat(DokumentSteuer.angenommen(null, new BigDecimal("0.1900"),
                dokument(Steuerart.BAULEISTUNG_13B, "0")).satz()).isEqualByComparingTo("0.19");
    }

    @Test
    void altFreigabeMitNullProzentWirdNieBauleistung_auchWennDasDokumentEsJetztIst() {
        // Vor V475 gab es § 13b nicht: Der Kunde hat nie eine Bauleistung nach § 13b angenommen
        assertThat(DokumentSteuer.angenommen(null, new BigDecimal("0.0000"),
                dokument(Steuerart.BAULEISTUNG_13B, "0"))).isEqualTo(DokumentSteuer.fuer(Steuerart.KLEINUNTERNEHMER));
    }

    @Test
    void altFreigabeOhneSatzNimmtDasDokument_ohneDokumentDieRegelbesteuerung() {
        assertThat(DokumentSteuer.angenommen(null, null, dokument(Steuerart.KLEINUNTERNEHMER, "0")).satz())
                .isEqualByComparingTo("0");
        assertThat(DokumentSteuer.angenommen(null, null, null)).isEqualTo(DokumentSteuer.fuer(Steuerart.REGEL));
        assertThat(DokumentSteuer.angenommen(null, new BigDecimal("0.07"), null).satz()).isEqualByComparingTo("0.07");
    }
}
