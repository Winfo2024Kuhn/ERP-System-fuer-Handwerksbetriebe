package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.Test;

/** Gutschriften werden zur Minderung und bekommen keinen gezahlten Betrag (Issue #545). */
class DokumentBetragsvorzeichenTest {

    private static LieferantGeschaeftsdokument automatischBezahlt() {
        var gd = new LieferantGeschaeftsdokument();
        gd.setBetragNetto(new BigDecimal("100.00"));
        gd.setBetragBrutto(new BigDecimal("119.00"));
        gd.setDokumentDatum(LocalDate.of(2026, 12, 1));
        gd.setSkontoProzent(new BigDecimal("2"));
        gd.setSkontoTage(8);
        // Läuft in der Analyse vor dem Vorzeichen – der Typ steht da noch nicht fest.
        gd.markiereAutomatischBezahlt(LocalDate.of(2026, 12, 3));
        return gd;
    }

    @Test
    void gutschriftWirdMinderungOhneGezahltenBetrag() {
        var gd = automatischBezahlt();

        DokumentBetragsvorzeichen.normalisiereGutschrift(gd, LieferantDokumentTyp.GUTSCHRIFT);

        assertThat(gd.getBetragBrutto()).isEqualByComparingTo("-119.00");
        assertThat(gd.getBetragNetto()).isEqualByComparingTo("-100.00");
        assertThat(gd.getBezahlt()).isTrue();
        assertThat(gd.getTatsaechlichGezahlt()).isNull();
        assertThat(gd.getMitSkonto()).isFalse();
        assertThat(gd.getGezahltBestaetigen()).isFalse();
    }

    @Test
    void rechnungBehaeltIhrenBetrag() {
        var gd = automatischBezahlt();

        DokumentBetragsvorzeichen.normalisiereGutschrift(gd, LieferantDokumentTyp.RECHNUNG);

        assertThat(gd.getBetragBrutto()).isEqualByComparingTo("119.00");
        assertThat(gd.getTatsaechlichGezahlt()).isEqualByComparingTo("116.62");
        assertThat(gd.getGezahltBestaetigen()).isTrue();
    }
}
