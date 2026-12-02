package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Abwesend;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.UrlaubVorher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

class BerichtMonateTest {

    private static final LocalDate SEP_1 = LocalDate.of(2026, 9, 1);
    private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);

    @Test
    void stundenkontoLaeuftExaktFortUndEndetBeimStandDesBerichts() {
        var korrekturen = List.of(new Korrektur(LocalDate.of(2026, 10, 15), KorrekturTyp.STUNDEN, d("1.50"), "Musterfahrt"));
        var bericht = bericht(SEP_1, NOV_30, Set.of(), korrekturen, konto(d("0"), d("0"), d("0")),
                UrlaubVorher.KEINER);

        List<BerichtMonate.Monat> monate = bericht.monate();

        assertThat(monate).extracting(BerichtMonate.Monat::von)
                .containsExactly(SEP_1, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1));
        BigDecimal stand = bericht.stundenkontoVorher();
        for (BerichtMonate.Monat m : monate) {
            stand = stand.add(m.summen().differenz()).add(m.korrekturen());
            assertThat(m.stundenkonto()).isEqualByComparingTo(stand);
        }
        assertThat(monate.get(1).korrekturen()).isEqualByComparingTo("1.50");
        assertThat(monate.get(monate.size() - 1).stundenkonto()).isEqualByComparingTo(bericht.stundenkonto().stand());
        // Summenzeile = Kacheln oben
        assertThat(summe(monate, m -> m.summen().soll())).isEqualByComparingTo(bericht.summen().soll());
        assertThat(summe(monate, m -> m.summen().ist())).isEqualByComparingTo(bericht.summen().ist());
        assertThat(summe(monate, m -> m.summen().differenz())).isEqualByComparingTo(bericht.summen().differenz());
        assertThat(summe(monate, BerichtMonate.Monat::korrekturen))
                .isEqualByComparingTo(bericht.stundenkonto().korrekturen());
    }

    @Test
    void resturlaubAmMonatsendeErklaertSichMitGeplant() {
        // Anspruch 30, Korrektur +17 (im März), 20 Tage vor September genommen, im Zeitraum 3 Tage, 2 Tage geplant
        Set<LocalDate> urlaub = Set.of(LocalDate.of(2026, 9, 14), LocalDate.of(2026, 9, 15), LocalDate.of(2026, 11, 2));
        var konto = konto(d("17"), d("23"), d("2"));
        var bericht = bericht(SEP_1, NOV_30, urlaub, List.of(), konto, new UrlaubVorher(d("20"), d("17")));

        List<BerichtMonate.Monat> monate = bericht.monate();

        assertThat(monate).extracting(BerichtMonate.Monat::urlaubGenommen)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(d("2"), d("0"), d("1"));
        // 30 + 17 − 20 − 2 = 25, dann 25, dann 24
        assertThat(monate).extracting(BerichtMonate.Monat::resturlaub)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(d("25"), d("25"), d("24"));
        BigDecimal letzter = monate.get(monate.size() - 1).resturlaub();
        assertThat(letzter.subtract(konto.geplant())).isEqualByComparingTo(konto.verbleibend());
        assertThat(summe(monate, BerichtMonate.Monat::urlaubGenommen)).isEqualByComparingTo(bericht.summen().urlaubTage());
    }

    @Test
    void urlaubskorrekturImZeitraumZaehltAbIhremMonatUndVerfallNachDemStichtag() {
        var korrekturen = List.of(new Korrektur(LocalDate.of(2026, 10, 1), KorrekturTyp.URLAUB, d("2"), null));
        var konto = new Urlaubskonto(2026, d("30"), d("5"), false, LocalDate.of(2026, 9, 30), d("5"), d("0"), d("0"),
                d("0"), d("2"), d("32"));
        var bericht = bericht(SEP_1, NOV_30, Set.of(), korrekturen, konto, UrlaubVorher.KEINER);

        assertThat(bericht.monate()).extracting(BerichtMonate.Monat::resturlaub)
                .usingElementComparator(BigDecimal::compareTo).containsExactly(d("35"), d("32"), d("32"));
    }

    @Test
    void monateAusDemVorjahrZeigenKeinenResturlaub() {
        var bericht = bericht(LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 31), Set.of(), List.of(),
                konto(d("0"), d("0"), d("0")), UrlaubVorher.KEINER);

        var monate = bericht.monate();

        assertThat(monate.get(0).resturlaub()).isNull();
        assertThat(monate.get(1).resturlaub()).isEqualByComparingTo("30");
    }

    @Test
    void urlaubskorrekturAusDemVorjahrZaehltNichtFuersNeueUrlaubsjahr() {
        var korrekturen = List.of(new Korrektur(LocalDate.of(2025, 12, 10), KorrekturTyp.URLAUB, d("5"), null));
        var bericht = bericht(LocalDate.of(2025, 12, 1), LocalDate.of(2026, 1, 31), Set.of(), korrekturen,
                konto(d("0"), d("0"), d("0")), UrlaubVorher.KEINER);

        assertThat(bericht.monate().get(1).resturlaub()).isEqualByComparingTo("30");
    }

    @Test
    void zeigtSichNurBeiMehrAlsEinemMonat() {
        assertThat(BerichtMonate.anzeigen(bericht(SEP_1, LocalDate.of(2026, 9, 30), Set.of(), List.of(),
                konto(d("0"), d("0"), d("0")), UrlaubVorher.KEINER))).isFalse();
        assertThat(BerichtMonate.anzeigen(bericht(LocalDate.of(2026, 9, 30), LocalDate.of(2026, 10, 1), Set.of(),
                List.of(), konto(d("0"), d("0"), d("0")), UrlaubVorher.KEINER))).isTrue();
    }

    private static Urlaubskonto konto(BigDecimal korrektur, BigDecimal genommen, BigDecimal geplant) {
        BigDecimal rest = d("30").add(korrektur).subtract(genommen).subtract(geplant);
        return new Urlaubskonto(2026, d("30"), d("0"), false, null, d("0"), d("0"), genommen, geplant, korrektur, rest);
    }

    private static MitarbeiterBerichtDaten bericht(LocalDate von, LocalDate bis, Set<LocalDate> urlaub,
            List<Korrektur> korrekturen, Urlaubskonto konto, UrlaubVorher vorher) {
        List<Tag> tage = new ArrayList<>();
        for (LocalDate d = von; !d.isAfter(bis); d = d.plusDays(1)) {
            boolean werktag = d.getDayOfWeek().getValue() <= 5;
            List<Abwesend> abw = urlaub.contains(d) ? List.of(new Abwesend(Abwesenheitsart.URLAUB, d("7"), d("1")))
                    : List.of();
            BigDecimal arbeit = werktag && abw.isEmpty() ? d("7.33") : BigDecimal.ZERO;
            tage.add(new Tag(d, werktag ? d("7") : BigDecimal.ZERO, arbeit, abw, null, BigDecimal.ZERO));
        }
        return new MitarbeiterBerichtDaten("Max Mustermann", von, bis, tage, korrekturen, d("66.25"), konto, vorher);
    }

    private static BigDecimal summe(List<BerichtMonate.Monat> monate, Function<BerichtMonate.Monat, BigDecimal> w) {
        return monate.stream().map(w).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal d(String wert) {
        return new BigDecimal(wert);
    }
}
