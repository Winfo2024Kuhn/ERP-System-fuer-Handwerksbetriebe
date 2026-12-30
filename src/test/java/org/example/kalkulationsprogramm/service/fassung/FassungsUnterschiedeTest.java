package org.example.kalkulationsprogramm.service.fassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.ARTIKEL;
import static org.example.kalkulationsprogramm.service.fassung.FassungsTestdaten.ware;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich.Stand;
import org.junit.jupiter.api.Test;

class FassungsUnterschiedeTest {

    private static Stand stand(String netto, LocalDate termin, List<AusgelesenePosition> artikel) {
        return new Stand(LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, null, netto == null ? null : new BigDecimal(netto),
                null, termin, artikel);
    }

    @Test
    void rabatt() {
        assertThat(FassungsUnterschiede.texte(stand("980.00", null, ARTIKEL), stand("1000.00", null, ARTIKEL)))
                .containsExactly("gleiche Artikel", "2 % günstiger");
        assertThat(FassungsUnterschiede.texte(stand("1025.00", null, null), stand("1000.00", null, null)))
                .containsExactly("2,5 % teurer");
    }

    @Test
    void winzigerUnterschiedStehtInEuro() {
        assertThat(FassungsUnterschiede.texte(stand("9999.50", null, null), stand("10000.00", null, null)))
                .containsExactly("0,50 € günstiger");
    }

    @Test
    void zusaetzlicherUndFehlenderArtikel() {
        var mehr = Stream.concat(ARTIKEL.stream(), Stream.of(ware("Winkelstahl 30x30x3", "2"))).toList();

        assertThat(FassungsUnterschiede.texte(stand(null, null, mehr), stand(null, null, ARTIKEL)))
                .containsExactly("1 Artikel neu: Winkelstahl 30x30x3");
        assertThat(FassungsUnterschiede.texte(stand(null, null, ARTIKEL), stand(null, null, mehr)))
                .containsExactly("1 Artikel weniger: Winkelstahl 30x30x3");
        assertThat(FassungsUnterschiede.texte(stand(null, null, ARTIKEL.subList(0, 1)), stand(null, null, ARTIKEL)))
                .containsExactly("2 Artikel weniger");
    }

    @Test
    void geaenderteMenge() {
        var andere = List.of(ware("Flachstahl 50x5 S235", "12.50"), ARTIKEL.get(1), ARTIKEL.get(2));

        assertThat(FassungsUnterschiede.texte(stand(null, null, andere), stand(null, null, ARTIKEL)))
                .containsExactly("Menge jetzt 12,5 statt 10: Flachstahl 50x5 S235");
    }

    @Test
    void verschobenerTermin() {
        LocalDate alt = LocalDate.of(2026, 10, 15);

        assertThat(FassungsUnterschiede.texte(stand(null, alt.plusDays(7), null), stand(null, alt, null)))
                .containsExactly("Liefertermin jetzt 22.10.2026 statt 15.10.2026");
        assertThat(FassungsUnterschiede.texte(stand(null, null, null), stand(null, alt, null))).isEmpty();
    }
}
