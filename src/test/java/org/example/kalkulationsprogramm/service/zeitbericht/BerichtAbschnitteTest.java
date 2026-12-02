package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Summen;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class BerichtAbschnitteTest {

    /** Mo–Do 9 Std. gearbeitet, Soll Mo–Fr 7 Std.: Freitag steht mit -7,00 da, die Woche gleicht sich aus. */
    private static List<Tag> tage(LocalDate von, LocalDate bis) {
        List<Tag> tage = new ArrayList<>();
        for (LocalDate d = von; !d.isAfter(bis); d = d.plusDays(1)) {
            boolean werktag = d.getDayOfWeek().getValue() <= 5;
            boolean langerTag = d.getDayOfWeek().getValue() <= 4;
            tage.add(new Tag(d, werktag ? new BigDecimal("7.00") : BigDecimal.ZERO,
                    langerTag ? new BigDecimal("8.88") : BigDecimal.ZERO, List.of(), null, BigDecimal.ZERO));
        }
        return tage;
    }

    @Test
    void wochenMontagBisSonntagMitAngebrochenenRaendern() {
        // Mi 28.10.2026 bis Di 10.11.2026
        List<Tag> tage = tage(LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 10));

        var wochen = BerichtAbschnitte.wochen(tage);

        assertThat(wochen).extracting(BerichtAbschnitte.Abschnitt::von, BerichtAbschnitte.Abschnitt::bis)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 1)),
                        org.assertj.core.groups.Tuple.tuple(LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 8)),
                        org.assertj.core.groups.Tuple.tuple(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 10)));
        assertThat(wochen.get(1).bis().getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
        // volle Woche: 4 × 8,88 = 35,52 gegen 35,00 Soll
        assertThat(wochen.get(1).summen().arbeit()).isEqualByComparingTo("35.52");
        assertThat(wochen.get(1).summen().differenz()).isEqualByComparingTo("0.52");
        summeDerAbschnitteIstGesamtsumme(tage, wochen);
    }

    @Test
    void monateJeAngebrochenemKalendermonat() {
        List<Tag> tage = tage(LocalDate.of(2026, 10, 15), LocalDate.of(2026, 12, 3));

        var monate = BerichtAbschnitte.monate(tage);

        assertThat(monate).extracting(BerichtAbschnitte.Abschnitt::von).containsExactly(
                LocalDate.of(2026, 10, 15), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1));
        assertThat(monate).extracting(BerichtAbschnitte.Abschnitt::bis).containsExactly(
                LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3));
        summeDerAbschnitteIstGesamtsumme(tage, monate);
    }

    @Test
    void ohneTageKeineAbschnitte() {
        assertThat(BerichtAbschnitte.wochen(List.of())).isEmpty();
        assertThat(BerichtAbschnitte.monate(List.of())).isEmpty();
    }

    private static void summeDerAbschnitteIstGesamtsumme(List<Tag> tage, List<BerichtAbschnitte.Abschnitt> teile) {
        Summen gesamt = Summen.aus(tage);
        assertThat(summe(teile, Summen::soll)).isEqualByComparingTo(gesamt.soll());
        assertThat(summe(teile, Summen::arbeit)).isEqualByComparingTo(gesamt.arbeit());
        assertThat(summe(teile, Summen::ist)).isEqualByComparingTo(gesamt.ist());
        assertThat(summe(teile, Summen::differenz)).isEqualByComparingTo(gesamt.differenz());
    }

    private static BigDecimal summe(List<BerichtAbschnitte.Abschnitt> teile, Function<Summen, BigDecimal> wert) {
        return teile.stream().map(t -> wert.apply(t.summen())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
