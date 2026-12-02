package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/**
 * Regel für den Zahlstatus von Lieferanten-Rechnungen: {@code bezahlt} ist die
 * einzige Wahrheit, {@code bereitsGezahlt} sagt nur, dass das Programm die
 * Zahlung selbst erkannt hat.
 */
class LieferantGeschaeftsdokumentZahlstatusTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 2);

    @Test
    void automatischBezahltSetztBeideFlagsUndRechnungsdatumAlsBezahltAm() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setDokumentDatum(LocalDate.of(2026, 11, 24));

        gd.markiereAutomatischBezahlt(HEUTE);

        assertThat(gd.getBereitsGezahlt()).isTrue();
        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getBezahltAm()).isEqualTo(LocalDate.of(2026, 11, 24));
    }

    @Test
    void automatischBezahltOhneRechnungsdatumNimmtHeute() {
        var gd = new LieferantGeschaeftsdokument();

        gd.markiereAutomatischBezahlt(HEUTE);

        assertThat(gd.getBezahltAm()).isEqualTo(HEUTE);
    }

    @Test
    void automatischBezahltLaesstVorhandenesBezahltAmStehen() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setDokumentDatum(LocalDate.of(2026, 11, 24));
        gd.setBezahltAm(LocalDate.of(2026, 11, 30));

        gd.markiereAutomatischBezahlt(HEUTE);

        assertThat(gd.getBezahltAm()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void ausDerDatenbankGeladenAendertDieAutomatikNichts() {
        // Wer den Haken von Hand herausgenommen hat, bekommt ihn nicht durch eine
        // Neu-Analyse oder einen zweiten Vorauskasse-Lauf zurück.
        var gd = new LieferantGeschaeftsdokument();
        gd.setzeBezahltVonHand(false);
        gd.beimLadenMerken();

        gd.markiereAutomatischBezahlt(HEUTE);

        assertThat(gd.istNeuAngelegt()).isFalse();
        assertThat(gd.getBezahlt()).isFalse();
        assertThat(gd.getBereitsGezahlt()).isFalse();
        assertThat(gd.getBezahltAm()).isNull();
    }

    @Test
    void neuAngelegtIstStandard() {
        assertThat(new LieferantGeschaeftsdokument().istNeuAngelegt()).isTrue();
    }

    @Test
    void markiereWennErkanntWirktNurBeiTrue() {
        var nichtErkannt = new LieferantGeschaeftsdokument();
        nichtErkannt.markiereAutomatischBezahltWenn(null, HEUTE);
        nichtErkannt.markiereAutomatischBezahltWenn(false, HEUTE);
        assertThat(nichtErkannt.getBezahlt()).isFalse();
        assertThat(nichtErkannt.getBereitsGezahlt()).isFalse();
        assertThat(nichtErkannt.getBezahltAm()).isNull();

        var erkannt = new LieferantGeschaeftsdokument();
        erkannt.markiereAutomatischBezahltWenn(true, HEUTE);
        assertThat(erkannt.getBezahlt()).isTrue();
        assertThat(erkannt.getBereitsGezahlt()).isTrue();
    }

    @Test
    void hakenVonHandRausSetztAuchAutomatischErkanntZurueck() {
        var gd = new LieferantGeschaeftsdokument();
        gd.markiereAutomatischBezahlt(HEUTE);

        gd.setzeBezahltVonHand(false);

        assertThat(gd.getBezahlt()).isFalse();
        assertThat(gd.getBereitsGezahlt()).isFalse();
    }

    @Test
    void hakenVonHandRinLaesstAutomatischErkanntUnveraendert() {
        var automatisch = new LieferantGeschaeftsdokument();
        automatisch.markiereAutomatischBezahlt(HEUTE);
        automatisch.setzeBezahltVonHand(true);
        assertThat(automatisch.getBezahlt()).isTrue();
        assertThat(automatisch.getBereitsGezahlt()).isTrue();

        var vonHand = new LieferantGeschaeftsdokument();
        vonHand.setzeBezahltVonHand(true);
        assertThat(vonHand.getBezahlt()).isTrue();
        assertThat(vonHand.getBereitsGezahlt()).isFalse();
    }
}
