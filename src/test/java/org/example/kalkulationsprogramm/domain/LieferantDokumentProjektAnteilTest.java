package org.example.kalkulationsprogramm.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Eine Gutschrift mindert die Kosten, egal mit welchem Vorzeichen Beleg und Eingabe kommen. */
class LieferantDokumentProjektAnteilTest {

    private static LieferantDokumentProjektAnteil anteil(LieferantDokumentTyp typ) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setTyp(typ);
        LieferantDokumentProjektAnteil a = new LieferantDokumentProjektAnteil();
        a.setDokument(dokument);
        return a;
    }

    @ParameterizedTest
    @CsvSource({ "GUTSCHRIFT,-200.00,-100.00", "GUTSCHRIFT,200.00,-100.00", "RECHNUNG,200.00,100.00" })
    void prozent(LieferantDokumentTyp typ, BigDecimal brutto, BigDecimal erwartet) {
        var a = anteil(typ);
        a.setProzent(50);
        a.berechneAnteil(null, brutto);

        assertThat(a.getBerechneterBetrag()).isEqualByComparingTo(erwartet);
    }

    @ParameterizedTest
    @CsvSource({ "GUTSCHRIFT,-90.00,-30.00", "GUTSCHRIFT,90.00,-30.00", "RECHNUNG,90.00,30.00" })
    void jahresanteilAuchBeiPositivGespeicherten(LieferantDokumentTyp typ, BigDecimal gespeichert,
            BigDecimal erwartet) {
        var a = anteil(typ);
        a.setBerechneterBetrag(gespeichert);
        a.setStreckungJahre(3);

        assertThat(a.getJahresanteil()).isEqualByComparingTo(erwartet);
    }
}
