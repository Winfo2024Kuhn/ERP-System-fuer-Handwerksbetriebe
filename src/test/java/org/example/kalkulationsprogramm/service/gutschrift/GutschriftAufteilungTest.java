package org.example.kalkulationsprogramm.service.gutschrift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.gutschrift.GutschriftTestdaten.anteil;
import static org.example.kalkulationsprogramm.service.gutschrift.GutschriftTestdaten.gutschrift;
import static org.example.kalkulationsprogramm.service.gutschrift.GutschriftTestdaten.kostenstelle;
import static org.example.kalkulationsprogramm.service.gutschrift.GutschriftTestdaten.position;
import static org.example.kalkulationsprogramm.service.gutschrift.GutschriftTestdaten.projekt;
import static org.example.kalkulationsprogramm.service.gutschrift.GutschriftTestdaten.rechnung;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag.Art;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Beleg;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Ergebnis;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Wohin geht der Betrag einer Gutschrift? Alle Belege sind erfunden. */
class GutschriftAufteilungTest {

    private final Beleg rechnung = rechnung("1000.00", "1190.00");
    private final Beleg gutschrift = gutschrift("-200.00", "-238.00");
    private final Projekt eins = projekt(1);
    private final Projekt zwei = projekt(2);

    private Ergebnis ergebnis() {
        return GutschriftAufteilung.von(gutschrift, rechnung);
    }

    private static List<String> betraege(Ergebnis ergebnis) {
        return ergebnis.ziele().stream().map(z -> z.betrag().toPlainString()).toList();
    }

    @ParameterizedTest
    @CsvSource({ "-200.00,-238.00", "200.00,238.00" })
    @DisplayName("Ein Ziel: alles dorthin, positiv, auch bei alten positiv gespeicherten Gutschriften")
    void einZiel(String netto, String brutto) {
        anteil(rechnung, eins, null, "1190.00", 100);

        Ergebnis e = GutschriftAufteilung.von(gutschrift(netto, brutto), rechnung);

        assertThat(e.art()).isEqualTo(Art.GESAMT);
        assertThat(betraege(e)).containsExactly("238.00");
        assertThat(e.ziele().getFirst().ziel().projektId()).isEqualTo(1L);
        assertThat(e.ziele().getFirst().prozent()).isEqualTo(100);
        assertThat(e.hinweis()).isNull();
    }

    @Test
    @DisplayName("Ein Ziel gilt auch mit Ware auf der Gutschrift und bei nur teilweise zugeordneter Rechnung")
    void einZielMitWare() {
        anteil(rechnung, eins, null, "500.00", null);
        anteil(rechnung, eins, null, "100.00", null);
        position(gutschrift, PositionsArt.WARE, "Irgendein Artikel", "-200.00", null);

        assertThat(betraege(ergebnis())).containsExactly("238.00");
        assertThat(ergebnis().ziele().getFirst().prozent()).as("Rechnung nach festen Beträgen").isNull();
    }

    @Test
    @DisplayName("Kostenstelle netto, samt Streckung der Rechnung")
    void kostenstelleNetto() {
        var a = anteil(rechnung, null, kostenstelle(3), "1000.00", 100);
        a.setStreckungJahre(3);
        a.setStreckungStartJahr(2025);

        Ergebnis e = ergebnis();

        assertThat(betraege(e)).containsExactly("200.00");
        assertThat(e.ziele().getFirst().vorlage().getStreckungJahre()).isEqualTo(3);
    }

    @Test
    @DisplayName("Nur Rabatt auf der Gutschrift: 60 zu 40 wie die Rechnung")
    void rabattImVerhaeltnis() {
        anteil(rechnung, eins, null, "714.00", 60);
        anteil(rechnung, zwei, null, "476.00", 40);
        position(gutschrift, PositionsArt.RABATT, "Bonus", "-200.00", null);

        Ergebnis e = ergebnis();

        assertThat(e.art()).isEqualTo(Art.GESAMT);
        assertThat(betraege(e)).containsExactly("142.80", "95.20");
        assertThat(e.ziele()).extracting(GutschriftAufteilung.Zielbetrag::prozent).containsExactly(60, 40);
    }

    @Test
    @DisplayName("Projekt brutto und Kostenstelle netto, trotzdem 50 zu 50")
    void gemischt() {
        anteil(rechnung, eins, null, "595.00", null);
        anteil(rechnung, null, kostenstelle(3), "500.00", null);
        position(gutschrift, PositionsArt.RABATT, "Bonus", "-200.00", null);

        assertThat(betraege(ergebnis())).containsExactly("119.00", "100.00");
    }

    @Test
    @DisplayName("Der Rundungsrest geht ans größte Ziel, die Summe geht auf")
    void rundungsrest() {
        anteil(rechnung, eins, null, "392.70", 33);
        anteil(rechnung, zwei, null, "392.70", 33);
        anteil(rechnung, projekt(3), null, "404.60", 34);
        Beleg klein = gutschrift("-0.84", "-1.00");
        position(klein, PositionsArt.RABATT, "Bonus", "-0.84", null);

        Ergebnis e = GutschriftAufteilung.von(klein, rechnung);

        assertThat(betraege(e)).containsExactly("0.33", "0.33", "0.34");
        assertThat(e.ziele().stream().map(GutschriftAufteilung.Zielbetrag::betrag)
                .reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("1.00");
    }

    private void rechnungNachPositionen() {
        anteil(rechnung, eins, null, "714.00", null);
        anteil(rechnung, zwei, null, "476.00", null);
        position(rechnung, PositionsArt.WARE, "Flachstahl 50x5 S235", "600.00", eins);
        position(rechnung, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "400.00", zwei);
    }

    @Test
    @DisplayName("Zurückgeschickter Artikel: der Betrag geht ans Projekt dieser Position")
    void nachPosition() {
        rechnungNachPositionen();
        var zeile = position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-200.00", null);

        Ergebnis e = ergebnis();

        assertThat(e.art()).isEqualTo(Art.POSITION);
        assertThat(e.ziele()).singleElement().satisfies(z -> {
            assertThat(z.ziel().projektId()).isEqualTo(2L);
            assertThat(z.betrag()).isEqualByComparingTo("238.00");
        });
        assertThat(e.positionsZiele()).containsOnlyKeys(zeile.getId());
    }

    @Test
    @DisplayName("Eine Zeile passt zu keiner Position: unklar, nichts geraten")
    void unklar() {
        rechnungNachPositionen();
        position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-100.00", null);
        position(gutschrift, PositionsArt.WARE, "Edelstahlblech geschliffen 2mm", "-100.00", null);

        assertUnklar(ergebnis());
    }

    @Test
    @DisplayName("Derselbe Artikel steht zweimal auf der Rechnung, für zwei Projekte: unklar")
    void artikelInZweiProjekten() {
        rechnungNachPositionen();
        position(rechnung, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "0.00", eins);
        position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-200.00", null);

        assertUnklar(ergebnis());
    }

    @Test
    @DisplayName("Nach neuem Auslesen passt auch eine Position ohne Ziel: unklar, das Ziel der anderen gilt nicht")
    void passtAuchZuPositionOhneZiel() {
        rechnungNachPositionen();
        position(rechnung, PositionsArt.WARE, "Rundrohr 42x2 verzinkt lang", "50.00", null);
        position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-200.00", null);

        assertUnklar(ergebnis());
    }

    @Test
    @DisplayName("Eine Position ohne Ziel, die nicht passt, stört nicht")
    void andereWareOhneZiel() {
        rechnungNachPositionen();
        position(rechnung, PositionsArt.WARE, "Edelstahlblech geschliffen 2mm", "50.00", null);
        position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-200.00", null);

        assertThat(ergebnis().art()).isEqualTo(Art.POSITION);
    }

    @Test
    @DisplayName("Rechnung nach Prozent geteilt, Ware gutgeschrieben: unklar, weil die Positionen kein Ziel haben")
    void wareOhnePositionsziele() {
        anteil(rechnung, eins, null, "714.00", 60);
        anteil(rechnung, zwei, null, "476.00", 40);
        position(rechnung, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "400.00", null);
        position(gutschrift, PositionsArt.WARE, "Rundrohr 42x2 verzinkt", "-200.00", null);

        assertUnklar(ergebnis());
    }

    @Test
    @DisplayName("Mehrere Ziele, aber keine Zeilen ausgelesen: unklar")
    void ohneZeilen() {
        anteil(rechnung, eins, null, "714.00", 60);
        anteil(rechnung, zwei, null, "476.00", 40);

        assertUnklar(ergebnis());
    }

    private static void assertUnklar(Ergebnis e) {
        assertThat(e.art()).isEqualTo(Art.UNKLAR);
        assertThat(e.ziele()).isEmpty();
        assertThat(e.hinweis()).startsWith("Bitte prüfen: ");
    }

    @Test
    @DisplayName("Rechnung noch nicht zugeordnet: der Hinweis nennt sie")
    void ohneZuordnung() {
        assertThat(ergebnis().hinweis()).isEqualTo("Ordne zuerst die Rechnung RE-10 zu.");
        assertThat(ergebnis().ziele()).isEmpty();

        rechnung.dokument().getGeschaeftsdaten().setDokumentNummer(" ");
        assertThat(ergebnis().hinweis()).isEqualTo("Ordne zuerst die Rechnung zu.");
    }

    @Test
    @DisplayName("Rechnung fürs Lager: die Gutschrift gehört auch dorthin")
    void lager() {
        rechnung.dokument().getGeschaeftsdaten().setLagerbestellung(true);

        assertThat(ergebnis().art()).isEqualTo(Art.UNKLAR);
        assertThat(ergebnis().hinweis()).contains("Lager");
    }

    @Test
    @DisplayName("Ohne Betrag auf der Gutschrift gibt es nichts aufzuteilen")
    void ohneBetrag() {
        anteil(rechnung, eins, null, "1190.00", 100);

        assertThat(GutschriftAufteilung.von(gutschrift(null, null), rechnung).hinweis()).contains("Betrag");
        assertThat(GutschriftAufteilung.von(gutschrift("0.00", "0.00"), rechnung).ziele()).isEmpty();
    }

    @Test
    @DisplayName("Der Stand ändert sich mit Ziel, Betrag und Streckung, sonst nicht")
    void stand() {
        var a = anteil(rechnung, null, kostenstelle(3), "1000.00", 100);
        String vorher = ergebnis().stand();
        assertThat(ergebnis().stand()).isEqualTo(vorher);

        a.setStreckungJahre(3);
        String gestreckt = ergebnis().stand();
        assertThat(gestreckt).isNotEqualTo(vorher);

        a.setKostenstelle(kostenstelle(4));
        assertThat(ergebnis().stand()).isNotIn(vorher, gestreckt);
    }
}
