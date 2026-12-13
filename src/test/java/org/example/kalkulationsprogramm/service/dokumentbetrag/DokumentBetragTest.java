package org.example.kalkulationsprogramm.service.dokumentbetrag;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.junit.jupiter.api.Test;

/**
 * Brutto- und Nettobetrag eines Angebots/einer Auftragsbestätigung, auch wenn die Beträge nie
 * gespeichert wurden (AB aus der digitalen Annahme vor #365). Nur Dummy-Daten.
 */
class DokumentBetragTest {

    /** 2 × 1.000 € + 1 optionale Position, die nicht zählt → 2.000 € netto. */
    static final String POSITIONEN = """
            {"blocks":[
              {"type":"TEXT","content":"<p>Sehr geehrter Herr Mustermann,</p>"},
              {"type":"SERVICE","title":"Gartentor","quantity":2,"price":1000.00},
              {"type":"SERVICE","title":"Wahlposition","quantity":1,"price":500.00,"optional":true}
            ]}""";

    @Test
    void gespeicherterBruttobetragGehtVor() {
        AusgangsGeschaeftsDokument ab = ab(POSITIONEN, new BigDecimal("0.19"));
        ab.setBetragBrutto(new BigDecimal("999.00"));

        assertThat(DokumentBetrag.brutto(ab)).isEqualByComparingTo("999.00");
    }

    @Test
    void ohneBruttoZaehltDerGespeicherteNettobetrag() {
        AusgangsGeschaeftsDokument ab = ab(POSITIONEN, new BigDecimal("0.19"));
        ab.setBetragNetto(new BigDecimal("100.00"));

        assertThat(DokumentBetrag.netto(ab)).isEqualByComparingTo("100.00");
        assertThat(DokumentBetrag.brutto(ab)).isEqualByComparingTo("119.00");
    }

    @Test
    void ohneBetraegeRechnetErAusDenEigenenPositionen() {
        AusgangsGeschaeftsDokument ab = ab(POSITIONEN, new BigDecimal("0.19"));

        assertThat(DokumentBetrag.netto(ab)).isEqualByComparingTo("2000.00");
        assertThat(DokumentBetrag.brutto(ab)).isEqualByComparingTo("2380.00");
    }

    @Test
    void ohneEigenenMwstSatzGiltDerDesVorgaengers() {
        AusgangsGeschaeftsDokument angebot = ab(null, new BigDecimal("0.07"));
        AusgangsGeschaeftsDokument ab = ab(POSITIONEN, null);
        ab.setVorgaenger(angebot);

        assertThat(DokumentBetrag.mwstSatz(ab)).isEqualByComparingTo("0.07");
        assertThat(DokumentBetrag.brutto(ab)).isEqualByComparingTo("2140.00");
    }

    @Test
    void ohneJedenMwstSatzGelten19Prozent() {
        AusgangsGeschaeftsDokument ab = ab(POSITIONEN, null);

        assertThat(DokumentBetrag.brutto(ab)).isEqualByComparingTo("2380.00");
    }

    @Test
    void ohneBetraegeUndOhnePositionenGibtEsKeinenBetrag() {
        AusgangsGeschaeftsDokument ab = ab(null, new BigDecimal("0.19"));

        assertThat(DokumentBetrag.netto(ab)).isNull();
        assertThat(DokumentBetrag.brutto(ab)).isNull();
        assertThat(DokumentBetrag.brutto(null)).isNull();
    }

    @Test
    void unlesbarePositionenGebenKeinenBetrag() {
        AusgangsGeschaeftsDokument ab = ab("kein json", new BigDecimal("0.19"));

        assertThat(DokumentBetrag.brutto(ab)).isNull();
    }

    @Test
    void bruttoAusNettoRundetAufCent() {
        assertThat(DokumentBetrag.bruttoAusNetto(new BigDecimal("10.01"), new BigDecimal("0.19")))
                .isEqualByComparingTo("11.91");
        assertThat(DokumentBetrag.bruttoAusNetto(new BigDecimal("10.00"), null))
                .isEqualByComparingTo("11.90");
    }

    private static AusgangsGeschaeftsDokument ab(String positionen, BigDecimal mwst) {
        AusgangsGeschaeftsDokument d = new AusgangsGeschaeftsDokument();
        d.setTyp(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG);
        d.setPositionenJson(positionen);
        d.setMwstSatz(mwst);
        return d;
    }
}
