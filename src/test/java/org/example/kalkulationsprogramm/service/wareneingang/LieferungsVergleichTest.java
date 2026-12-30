package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.EINHEIT_PRUEFEN;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.MEHR_ALS_BESTELLT;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.NICHT_BESTELLT;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.NOCH_OFFEN;
import static org.example.kalkulationsprogramm.domain.WareneingangHinweis.UNSICHER;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Bestellt, laut Lieferschein und schon geliefert nebeneinander. Nur Dummy-Daten. */
class LieferungsVergleichTest {

    private static final String FLACHSTAHL = "Flachstahl 50x5 S235JR";
    private static final String ROHR = "Rundrohr 42,4x2 verzinkt";

    private static GespeichertePosition zeile(long id, String nummer, String text, String menge, String einheit) {
        return new GespeichertePosition(id, 1L, PositionsArt.WARE, nummer, text,
                menge == null ? null : new BigDecimal(menge), einheit, null, null, null);
    }

    private static List<Position> vergleiche(List<GespeichertePosition> bestellt, List<GespeichertePosition> geliefert) {
        return LieferungsVergleich.vergleiche(bestellt, geliefert, List.of());
    }

    private static void pruefe(Position p, String schluessel, String bestellt, String laut, String schon,
            WareneingangHinweis hinweis) {
        assertThat(p.schluessel()).isEqualTo(schluessel);
        gleich("bestellt", p.bestellt(), bestellt);
        gleich("laut Lieferschein", p.lautLieferschein(), laut);
        gleich("schon geliefert", p.schonGeliefert(), schon);
        assertThat(p.hinweis()).isEqualTo(hinweis);
    }

    private static void gleich(String was, BigDecimal ist, String soll) {
        if (soll == null) {
            assertThat(ist).as(was).isNull();
        } else {
            assertThat(ist).as(was).isEqualByComparingTo(soll);
        }
    }

    // ===================== Teillieferungen =====================

    private static final List<GespeichertePosition> BESTELLUNG =
            List.of(zeile(1, null, FLACHSTAHL, "10", "Stk"), zeile(2, null, ROHR, "4", "Stk"));

    @Test
    void ersteTeillieferungIstNochOffenUndDasRohrFehlt() {
        List<Position> p = vergleiche(BESTELLUNG, List.of(zeile(11, null, FLACHSTAHL, "6", "Stk")));

        assertThat(p).hasSize(2);
        pruefe(p.get(0), "B2", "4", null, null, FEHLT_AUF_LIEFERSCHEIN);
        pruefe(p.get(1), "L11", "10", "6", null, NOCH_OFFEN);
    }

    @Test
    void zweiteTeillieferungMachtDieBestellungVoll() {
        List<Position> p = LieferungsVergleich.vergleiche(BESTELLUNG,
                List.of(zeile(21, null, FLACHSTAHL, "4", "Stk"), zeile(22, null, ROHR, "4", "Stk")),
                List.of(List.of(zeile(11, null, FLACHSTAHL, "6", "Stk"))));

        assertThat(p).hasSize(2);
        pruefe(p.get(0), "L21", "10", "4", "6", null);
        pruefe(p.get(1), "L22", "4", "4", null, null);
    }

    @Test
    void schonVollstaendigGeliefertesFehltInDerListe() {
        List<Position> p = LieferungsVergleich.vergleiche(BESTELLUNG, List.of(zeile(22, null, ROHR, "4", "Stk")),
                List.of(List.of(zeile(11, null, FLACHSTAHL, "6", "Stk")),
                        List.of(zeile(12, null, FLACHSTAHL, "4", "Stk"))));

        assertThat(p).extracting(Position::schluessel).containsExactly("L22");
    }

    @Test
    void mehrAlsBestelltAuchUeberMehrereLieferscheine() {
        List<Position> p = LieferungsVergleich.vergleiche(BESTELLUNG,
                List.of(zeile(21, null, FLACHSTAHL, "5", "Stk")),
                List.of(List.of(zeile(11, null, FLACHSTAHL, "6", "Stk"), zeile(12, null, ROHR, "4", "Stk"))));

        assertThat(p).singleElement().satisfies(x -> pruefe(x, "L21", "10", "5", "6", MEHR_ALS_BESTELLT));
    }

    // ===================== Mehrere Zeilen =====================

    @Test
    void mehrereZeilenDesselbenArtikelsWerdenZusammengezaehlt() {
        List<Position> p = vergleiche(List.of(zeile(1, "A-101", FLACHSTAHL, "10", "Stk")),
                List.of(zeile(11, "A-101", FLACHSTAHL, "6", "Stk"), zeile(12, "A-101", FLACHSTAHL, "4", "Stk")));

        assertThat(p).extracting(Position::schluessel).containsExactly("L11", "L12");
        assertThat(p).allSatisfy(x -> {
            assertThat(x.bestellt()).isEqualByComparingTo("10");
            assertThat(x.hinweis()).isNull();
        });
    }

    @Test
    void zweiBestellzeilenDesselbenArtikelsGegenEineLieferzeile() {
        List<Position> p = vergleiche(
                List.of(zeile(1, null, FLACHSTAHL, "5", "Stk"), zeile(2, null, FLACHSTAHL, "5", "Stk")),
                List.of(zeile(11, null, FLACHSTAHL, "10", "Stk")));

        assertThat(p).singleElement().satisfies(x -> pruefe(x, "L11", "10", "10", null, null));
    }

    // ===================== Nicht bestellt, unsicher, Einheiten =====================

    @Test
    void nichtBestelltesStehtVorDenPassenden() {
        List<Position> p = vergleiche(BESTELLUNG, List.of(zeile(11, null, FLACHSTAHL, "10", "Stk"),
                zeile(12, null, "Trennscheibe 125 Inox", "5", "Stk"), zeile(13, null, ROHR, "4", "Stk")));

        assertThat(p).extracting(Position::schluessel).containsExactly("L12", "L11", "L13");
        pruefe(p.get(0), "L12", null, "5", null, NICHT_BESTELLT);
    }

    @Test
    void andereAbmessungIstUnsicherUndZaehltNicht() {
        List<Position> p = vergleiche(List.of(zeile(1, null, "Flachstahl 50x5 S235JR 6m", "10", "Stk")),
                List.of(zeile(11, null, "Flachstahl 60x5 S235JR 6m", "3", "Stk"),
                        zeile(12, null, "Flachstahl 50x5 S235JR 6m", "10", "Stk")));

        assertThat(p).extracting(Position::schluessel).containsExactly("L11", "L12");
        pruefe(p.get(0), "L11", null, "3", null, UNSICHER);
        pruefe(p.get(1), "L12", "10", "10", null, null);
    }

    @Test
    void unsicheresPaarZeigtDieBestellungOhneSieAlsFehlendZuMelden() {
        List<Position> p = vergleiche(List.of(zeile(1, null, "Flachstahl 50x5 S235JR 6m", "10", "Stk")),
                List.of(zeile(11, null, "Flachstahl 60x5 S235JR 6m", "10", "Stk")));

        assertThat(p).singleElement().satisfies(x -> pruefe(x, "L11", "10", "10", null, UNSICHER));
    }

    @Test
    void widersprechendeAbmessungInDerEigenenSpalteIstUnsicher() {
        var bestellt = new GespeichertePosition(1L, 1L, PositionsArt.WARE, "A-101", "Flachstahl blank",
                BigDecimal.TEN, "Stk", "S235JR", null, "50x5");
        var geliefert = new GespeichertePosition(11L, 2L, PositionsArt.WARE, "A-101", "Flachstahl blank",
                BigDecimal.TEN, "Stk", "S235JR+AR", null, "50 x 6");
        assertThat(vergleiche(List.of(bestellt), List.of(geliefert))).singleElement()
                .extracting(Position::hinweis).isEqualTo(UNSICHER);
    }

    @Test
    void gleicheNummerFuerZweiVerschiedeneArtikelIstUnsicher() {
        List<Position> p = vergleiche(
                List.of(zeile(1, "A-101", "Rohr 3 Meter lang", "2", "Stk"), zeile(2, "A-101", "Rohr 6 Meter kurz", "2", "Stk")),
                List.of(zeile(11, "A-101", "Rohr", "2", "Stk")));
        assertThat(p.getFirst()).returns("L11", Position::schluessel).returns(UNSICHER, Position::hinweis);
    }

    @Test
    void verschiedeneEinheitenWerdenNieVerrechnet() {
        List<Position> p = vergleiche(BESTELLUNG,
                List.of(zeile(11, null, FLACHSTAHL, "60", "m"), zeile(12, null, ROHR, "4", null)));

        assertThat(p).extracting(Position::hinweis).containsExactly(EINHEIT_PRUEFEN, EINHEIT_PRUEFEN);
        pruefe(p.get(0), "L11", "10", "60", null, EINHEIT_PRUEFEN);
        assertThat(p.get(0).einheit()).isEqualTo("m");
        assertThat(p.get(0).bestelltEinheit()).isEqualTo("Stk");
    }

    @Test
    void andereEinheitEinerFrueherenLieferungVerhindertDasAusblenden() {
        List<Position> p = LieferungsVergleich.vergleiche(BESTELLUNG, List.of(zeile(22, null, ROHR, "4", "Stk")),
                List.of(List.of(zeile(11, null, FLACHSTAHL, "60", "m"))));

        pruefe(p.get(0), "B1", "10", null, null, FEHLT_AUF_LIEFERSCHEIN);
    }

    @ParameterizedTest
    @CsvSource({ "Stk,St.", "Stk,stück", "m,lfm", "KG,kg", "C62,Stk", ",", "Pal.,pal" })
    void gleichbedeutendeEinheitenZaehlenZusammen(String bestellt, String geliefert) {
        List<Position> p = vergleiche(List.of(zeile(1, null, ROHR, "4", bestellt)),
                List.of(zeile(11, null, ROHR, "4.000", geliefert)));
        assertThat(p).singleElement().extracting(Position::hinweis).isNull();
    }

    // ===================== Was die KI nicht sauber liest =====================

    @ParameterizedTest
    @CsvSource(value = { "null", "-3" }, nullValues = "null")
    void fehlendeUndNegativeMengeIstUnsicher(String menge) {
        List<Position> p = vergleiche(List.of(BESTELLUNG.get(1)), List.of(zeile(11, null, ROHR, menge, "Stk")));
        assertThat(p).singleElement().satisfies(x -> pruefe(x, "L11", "4", null, null, UNSICHER));
    }

    @Test
    void mengeNullStueckHeisstRestKommtNoch() {
        List<Position> p = vergleiche(List.of(BESTELLUNG.get(1)), List.of(zeile(11, null, ROHR, "0", "Stk")));
        assertThat(p).singleElement().satisfies(x -> pruefe(x, "L11", "4", "0", null, NOCH_OFFEN));
    }

    @Test
    void unlesbareBestellmengeIstUnsicher() {
        List<Position> p = vergleiche(List.of(zeile(1, null, ROHR, "0", "Stk")),
                List.of(zeile(11, null, ROHR, "4", "Stk")));
        assertThat(p).singleElement().satisfies(x -> pruefe(x, "L11", null, "4", null, UNSICHER));
    }

    @Test
    void nichtssagenderTextIstUnsicherStattNichtBestellt() {
        List<Position> p = vergleiche(BESTELLUNG, List.of(zeile(11, null, "Flachstahl", "6", "Stk")));
        assertThat(p.getFirst()).returns("L11", Position::schluessel).returns(UNSICHER, Position::hinweis);
    }

    // ===================== Ohne Vergleich =====================

    @Test
    void ohneBestellungZaehltNurDerLieferschein() {
        List<Position> p = vergleiche(List.of(),
                List.of(zeile(11, "A-1", ROHR, "4", "Stk"), zeile(12, null, FLACHSTAHL, null, "Stk")));

        assertThat(p).extracting(Position::schluessel).containsExactly("L12", "L11");
        pruefe(p.get(0), "L12", null, null, null, UNSICHER);
        pruefe(p.get(1), "L11", null, "4", null, null);
        assertThat(p.get(1).artikelnummer()).isEqualTo("A-1");
    }

    @Test
    void lieferscheinOhnePositionenErgibtKeineFehlendenPositionen() {
        assertThat(vergleiche(BESTELLUNG, List.of())).isEmpty();
    }

    /** Verglichen werden höchstens 300 Zeilen je Beleg; der Rest darf nicht „nicht bestellt“ heißen. */
    @Test
    void sehrLangeBestellungMachtUnbekanntesUnsicher() {
        List<GespeichertePosition> lang = IntStream.range(0, 320)
                .mapToObj(i -> zeile(i + 1, "ART-" + (1000 + i), "Schraube Muster " + i, "1", "Stk")).toList();
        List<Position> p = vergleiche(lang, List.of(zeile(999, "ART-1310", "Schraube Muster 310", "1", "Stk")));
        assertThat(p.getFirst()).returns("L999", Position::schluessel).returns(UNSICHER, Position::hinweis);
    }
}
