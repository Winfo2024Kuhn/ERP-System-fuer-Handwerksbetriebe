package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/**
 * Gezahlter Betrag einer Lieferanten-Rechnung (Issue #545): Vorschlag mit/ohne Skonto,
 * Bezahlen von Hand mit Betrag und das automatische Bezahlt-Setzen.
 */
class LieferantGeschaeftsdokumentGezahltTest {

    private static final LocalDate RECHNUNGSDATUM = LocalDate.of(2026, 12, 1);

    private static LieferantGeschaeftsdokument rechnung(String brutto, String skontoProzent, Integer skontoTage) {
        var gd = new LieferantGeschaeftsdokument();
        gd.setDokumentDatum(RECHNUNGSDATUM);
        gd.setBetragBrutto(brutto == null ? null : new BigDecimal(brutto));
        gd.setSkontoProzent(skontoProzent == null ? null : new BigDecimal(skontoProzent));
        gd.setSkontoTage(skontoTage);
        return gd;
    }

    @Test
    void skontoBetragUndFrist() {
        var gd = rechnung("1190.00", "2.00", 8);

        assertThat(gd.hatSkonto()).isTrue();
        assertThat(gd.betragMitSkonto()).isEqualByComparingTo("1166.20");
        assertThat(gd.skontoFrist()).isEqualTo(LocalDate.of(2026, 12, 9));
    }

    @Test
    void ohneSkontoKeinSkontoBetrag() {
        assertThat(rechnung("1190.00", null, 8).betragMitSkonto()).isNull();
        assertThat(rechnung("1190.00", "0", 8).hatSkonto()).isFalse();
        assertThat(rechnung(null, "2.00", 8).betragMitSkonto()).isNull();
        assertThat(rechnung("1190.00", "2.00", null).skontoFrist()).isNull();
    }

    @Test
    void vorschlagJeStichtag() {
        var gd = rechnung("1190.00", "2.00", 8);

        assertThat(gd.vorschlagGezahlt(LocalDate.of(2026, 12, 9))).isEqualByComparingTo("1166.20");
        assertThat(gd.vorschlagGezahlt(LocalDate.of(2026, 12, 10))).isEqualByComparingTo("1190.00");
        assertThat(rechnung("1190.00", "2.00", null).vorschlagGezahlt(RECHNUNGSDATUM))
                .isEqualByComparingTo("1190.00");
        assertThat(rechnung("1190.00", null, null).vorschlagGezahlt(RECHNUNGSDATUM)).isEqualByComparingTo("1190.00");
        assertThat(rechnung(null, "2.00", 8).vorschlagGezahlt(RECHNUNGSDATUM)).isNull();
    }

    @Test
    void bezahlenVonHandMitBetrag() {
        var gd = rechnung("1190.00", "2.00", 8);
        gd.setGezahltBestaetigen(true);

        gd.bezahleVonHand(new BigDecimal("1166.20"), LocalDate.of(2026, 12, 20));

        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getBezahltAm()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1166.20");
        assertThat(gd.getMitSkonto()).isTrue();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void mitSkontoNurWennWenigerAlsBrutto() {
        var gd = rechnung("1190.00", null, null);
        gd.bezahleVonHand(new BigDecimal("1200.00"), RECHNUNGSDATUM);
        assertThat(gd.getMitSkonto()).isFalse();

        var ohneBrutto = rechnung(null, null, null);
        ohneBrutto.bezahleVonHand(new BigDecimal("10.00"), RECHNUNGSDATUM);
        assertThat(ohneBrutto.getMitSkonto()).isFalse();
    }

    @Test
    void betragAendernLaesstDatumStehen() {
        var gd = rechnung("1190.00", null, null);
        gd.bezahleVonHand(new BigDecimal("1190.00"), RECHNUNGSDATUM);
        gd.setGezahltBestaetigen(true);

        gd.aendereGezahlt(new BigDecimal("1100.00"));

        assertThat(gd.getBezahltAm()).isEqualTo(RECHNUNGSDATUM);
        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1100.00");
        assertThat(gd.getMitSkonto()).isTrue();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void zuruecknehmenLeertAlles() {
        var gd = rechnung("1190.00", null, null);
        gd.markiereAutomatischBezahlt(RECHNUNGSDATUM);
        gd.setGezahltBestaetigen(true);

        gd.nimmBezahltZurueck();

        assertThat(gd.getBezahlt()).isFalse();
        assertThat(gd.getBereitsGezahlt()).isFalse();
        assertThat(gd.getBezahltAm()).isNull();
        assertThat(gd.getTatsaechlichGezahlt()).isNull();
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void automatischOhneSkontoBekommtBruttoOhneDialog() {
        var gd = rechnung("1190.00", null, null);

        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 3));

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1190.00");
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void automatischMitSkontoInDerFristBrauchtBestaetigung() {
        var gd = rechnung("1190.00", "2.00", 8);

        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 3));

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1166.20");
        assertThat(gd.getMitSkonto()).isTrue();
        assertThat(gd.getGezahltBestaetigen()).isTrue();
    }

    @Test
    void automatischMitSkontoNachDerFristBruttoUndTrotzdemBestaetigen() {
        var gd = rechnung("1190.00", "2.00", 8);

        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 20));

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1190.00");
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isTrue();
    }

    @Test
    void automatischLaesstVorhandenenBetragStehen() {
        var gd = rechnung("1190.00", "2.00", 8);
        gd.setTatsaechlichGezahlt(new BigDecimal("1000.00"));

        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 3));

        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("1000.00");
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    private static LieferantGeschaeftsdokument gutschrift(String brutto) {
        var gd = rechnung(brutto, "2.00", 8);
        var dokument = new LieferantDokument();
        dokument.setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        gd.setDokument(dokument);
        return gd;
    }

    @Test
    void gutschriftBekommtBeimAutomatischenBezahltKeinenBetrag() {
        var gd = gutschrift("-119.00");

        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 3));

        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getTatsaechlichGezahlt()).isNull();
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void negativerBetragGiltAuchOhneTypAlsGutschrift() {
        var gd = rechnung("-50.00", null, null);

        assertThat(gd.istGutschrift()).isTrue();
        assertThat(gd.vorschlagGezahlt(LocalDate.of(2026, 12, 3))).isNull();
    }

    @Test
    void gutschriftHatKeinenVorschlagUndKeinenSkontoBetrag() {
        var gd = gutschrift("-119.00");

        assertThat(gd.vorschlagGezahlt(LocalDate.of(2026, 12, 3))).isNull();
        assertThat(gd.betragMitSkonto()).isNull();
    }

    @Test
    void verwerfenLeertBetragUndBestaetigung() {
        var gd = rechnung("1190.00", "2.00", 8);
        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 3));

        gd.verwirfGezahltenBetrag();

        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getTatsaechlichGezahlt()).isNull();
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }
}
