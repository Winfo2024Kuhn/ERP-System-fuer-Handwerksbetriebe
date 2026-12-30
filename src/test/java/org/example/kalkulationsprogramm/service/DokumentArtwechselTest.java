package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.junit.jupiter.api.Test;

/** Aus einer zugeordneten Rechnung wird eine Gutschrift und zurück: Beleg und Anteile drehen gemeinsam ihr Vorzeichen. */
class DokumentArtwechselTest {

    private final LieferantDokument dokument = new LieferantDokument();
    private final LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
    private final LieferantDokumentProjektAnteil fest = anteil("60.00", null, "60.00");
    private final LieferantDokumentProjektAnteil prozent = anteil(null, 50, "59.00");

    private LieferantDokumentProjektAnteil anteil(String absolut, Integer prozent, String berechnet) {
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setAbsoluterBetrag(absolut == null ? null : new BigDecimal(absolut));
        a.setProzent(prozent);
        a.setBerechneterBetrag(new BigDecimal(berechnet));
        a.setDokument(dokument);
        dokument.getProjektAnteile().add(a);
        return a;
    }

    private void wechsle(LieferantDokumentTyp von, LieferantDokumentTyp nach) {
        dokument.setTyp(nach);
        DokumentBetragsvorzeichen.nachArtwechsel(dokument, von);
    }

    @Test
    void hinUndZurueck() {
        daten.setBetragNetto(new BigDecimal("100.00"));
        daten.setBetragBrutto(new BigDecimal("119.00"));
        dokument.setGeschaeftsdaten(daten);

        wechsle(LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.GUTSCHRIFT);

        assertThat(daten.getBetragNetto()).isEqualByComparingTo("-100");
        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("-119");
        assertThat(fest.getAbsoluterBetrag()).isEqualByComparingTo("-60");
        assertThat(fest.getBerechneterBetrag()).isEqualByComparingTo("-60");
        assertThat(prozent.getAbsoluterBetrag()).isNull();
        assertThat(prozent.getBerechneterBetrag()).isEqualByComparingTo("-59");

        wechsle(LieferantDokumentTyp.GUTSCHRIFT, LieferantDokumentTyp.RECHNUNG);

        assertThat(daten.getBetragBrutto()).isEqualByComparingTo("119");
        assertThat(fest.getAbsoluterBetrag()).isEqualByComparingTo("60");
        assertThat(fest.getBerechneterBetrag()).isEqualByComparingTo("60");
        assertThat(prozent.getBerechneterBetrag()).isEqualByComparingTo("59");
    }

    @Test
    void auchOhneGeschaeftsdaten() {
        wechsle(LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.GUTSCHRIFT);

        assertThat(fest.getBerechneterBetrag()).isEqualByComparingTo("-60");
    }

    /** Eine Rechnung mit Minusbetrag bleibt, wie sie ist, solange keine Gutschrift im Spiel ist. */
    @Test
    void andereArtenLassenDasVorzeichenStehen() {
        fest.setBerechneterBetrag(new BigDecimal("-60.00"));

        wechsle(LieferantDokumentTyp.SONSTIG, LieferantDokumentTyp.RECHNUNG);
        assertThat(fest.getBerechneterBetrag()).isEqualByComparingTo("-60");

        wechsle(LieferantDokumentTyp.RECHNUNG, LieferantDokumentTyp.RECHNUNG);
        assertThat(fest.getBerechneterBetrag()).isEqualByComparingTo("-60");
    }
}
