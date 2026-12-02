package org.example.kalkulationsprogramm.service.zeitbericht;

import org.example.kalkulationsprogramm.domain.KorrekturTyp;
import org.example.kalkulationsprogramm.service.Urlaubskonto;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Korrektur;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.UrlaubVorher;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MitarbeiterBerichtErklaerungTest {

    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);

    @Test
    void mehrGearbeitetMitStandVorherUndEnde() {
        var b = bericht("7.14", "72.07", List.of(), false);

        assertThat(MitarbeiterBerichtErklaerung.text(b)).isEqualTo(
                "Im Zeitraum 0,14 Std. über dem Soll. Mit dem Stand vom 31.12.2025 (+72,07) ergibt das "
                        + "ein Stundenkonto von +72,21 Std.");
    }

    @Test
    void mitKorrekturenUndZahlenWieInDerTabelle() {
        var korrektur = new Korrektur(JAN_1, KorrekturTyp.STUNDEN, new BigDecimal("1.50"), "Musterfahrt");
        var b = bericht("7.14", "72.07", List.of(korrektur), false);

        assertThat(MitarbeiterBerichtErklaerung.text(b)).endsWith(
                "Mit dem Stand vom 31.12.2025 (+72,07) und Korrekturen (+1,50) ergibt das ein Stundenkonto von "
                        + BerichtStunden.mitVorzeichen(b.stundenkonto().stand()) + " Std.");
        assertThat(b.stundenkonto().stand()).isEqualByComparingTo("73.71");
    }

    @Test
    void wenigerGenauUndGeschaeftsfuehrer() {
        assertThat(MitarbeiterBerichtErklaerung.text(bericht("0.75", "-3", List.of(), false)))
                .startsWith("Im Zeitraum 6,25 Std. unter dem Soll. Mit dem Stand vom 31.12.2025 (-3,00)");
        assertThat(MitarbeiterBerichtErklaerung.text(bericht("7", "0", List.of(), false)))
                .startsWith("Im Zeitraum genau das Soll erreicht. ");
        assertThat(MitarbeiterBerichtErklaerung.text(bericht("7.14", "0", List.of(), true)))
                .isEqualTo("Im Zeitraum 0,14 Std. über dem Soll.");
    }

    @Test
    void monatsueberschriftKuerztSehrLangeNamen() {
        var monat = new BerichtMonate.Monat(JAN_1, JAN_1, null, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                null);

        assertThat(MitarbeiterBerichtMonatePdf.ueberschrift(monat, "Max Mustermann"))
                .isEqualTo("Januar 2026 · Max Mustermann");
        String lang = MitarbeiterBerichtMonatePdf.ueberschrift(monat, "Max " + "Mustermann-".repeat(20));
        assertThat(lang).startsWith("Januar 2026 · Max Mustermann-").endsWith("…")
                .hasSize("Januar 2026 · ".length() + MitarbeiterBerichtMonatePdf.MAX_NAME);
    }

    private static MitarbeiterBerichtDaten bericht(String arbeit, String vorher, List<Korrektur> korrekturen,
            boolean geschaeftsfuehrer) {
        var tag = new Tag(JAN_1, new BigDecimal("7"), new BigDecimal(arbeit), List.of(), null, BigDecimal.ZERO);
        var konto = new Urlaubskonto(2026, BigDecimal.TEN, BigDecimal.ZERO, false, null, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN);
        return new MitarbeiterBerichtDaten("Max Mustermann", JAN_1, JAN_1, List.of(tag), korrekturen,
                new BigDecimal(vorher), konto, UrlaubVorher.KEINER, geschaeftsfuehrer);
    }
}
