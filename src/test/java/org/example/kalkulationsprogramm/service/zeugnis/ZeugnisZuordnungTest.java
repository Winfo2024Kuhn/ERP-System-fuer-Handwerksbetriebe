package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.ZeugnisEntscheidung;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Entscheidung;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Ergebnis;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Gewaehlt;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Herkunft;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Stand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ZeugnisZuordnungTest {

    private static final long LS = 100;
    private static final long LS_2 = 101;
    private static final long RE = 200;
    private static final long RE_2 = 201;

    private static GespeichertePosition ware(Long id, Long dokument, String text, String charge, String menge) {
        return new GespeichertePosition(id, dokument, PositionsArt.WARE, null, text, new BigDecimal(menge), "Stk",
                null, charge, null);
    }

    private static LieferbelegPosition ls(long id, String text, String charge) {
        return new LieferbelegPosition(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", (int) (id % 100),
                ware(id, LS, text, charge, "10"));
    }

    private static LieferbelegPosition re(long id, String text) {
        return re(id, RE, text, "10");
    }

    private static LieferbelegPosition re(long id, long dokument, String text, String menge) {
        return new LieferbelegPosition(LieferantDokumentTyp.RECHNUNG, "RE-1", (int) (id % 100),
                ware(id, dokument, text, null, menge));
    }

    private static GespeichertePosition zeile(String text, String werkstoff, String charge, String abmessung) {
        return new GespeichertePosition(null, null, PositionsArt.WARE, null, text, null, null, werkstoff, charge,
                abmessung);
    }

    private static final GespeichertePosition FLACH = zeile("Flachstahl", "S235JR", "123456", "50x5");

    private static Ergebnis rechne(List<LieferbelegPosition> ls, List<LieferbelegPosition> re, GespeichertePosition zeile) {
        return rechne(ls, re, zeile, null);
    }

    private static Ergebnis rechne(List<LieferbelegPosition> ls, List<LieferbelegPosition> re, GespeichertePosition zeile,
                                   Entscheidung entscheidung) {
        return new ZeugnisZuordnung(ls, ls.isEmpty(), re).zu(zeile, entscheidung);
    }

    private static List<Long> ids(List<LieferbelegPosition> positionen) {
        return positionen.stream().map(LieferbelegPosition::id).toList();
    }

    @Nested
    class Automatisch {

        @Test
        @DisplayName("Charge auf dem Lieferschein, von dort auf die Rechnung")
        void ueberDenLieferschein() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456"), ls(2, "Rundstahl 20 S235JR", "777777")),
                    List.of(re(11, "Flachstahl 50x5 S235JR"), re(12, "Rundstahl 20 S235JR")), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
            assertThat(e.herkunft()).isEqualTo(Herkunft.AUTOMATISCH);
            assertThat(ids(e.positionen())).containsExactly(1L, 11L);
            assertThat(e.vorschlaege()).isEmpty();
        }

        @Test
        @DisplayName("Ohne Lieferschein direkt auf die Rechnung")
        void direktAufDieRechnung() {
            Ergebnis e = rechne(List.of(), List.of(re(11, "Flachstahl 50x5 S235JR"), re(12, "Rundstahl 20 S235JR")), FLACH);

            assertThat(ids(e.positionen())).containsExactly(11L);
            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
        }

        @Test
        @DisplayName("Lieferschein ist da, die Rechnung fehlt noch")
        void rechnungKommtSpaeter() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456")), List.of(), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
            assertThat(ids(e.positionen())).containsExactly(1L);
        }

        @Test
        @DisplayName("Dieselbe Charge steht bei zwei Positionen des Lieferscheins: beide")
        void mehrerePositionenEinerCharge() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR L=3000", "123456"),
                            ls(2, "Flachstahl 50x5 S235JR L=6000", "123456")),
                    List.of(re(11, "Flachstahl 50x5 S235JR L=3000"), re(12, "Flachstahl 50x5 S235JR L=6000")), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
            assertThat(ids(e.positionen())).containsExactlyInAnyOrder(1L, 2L, 11L, 12L);
        }

        @Test
        @DisplayName("Ein Lieferschein auf zwei Rechnungen: Jede Position findet ihre")
        void lieferscheinAufZweiRechnungen() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456"), ls(2, "Rundstahl 20 S235JR", null)),
                    List.of(re(11, RE, "Rundstahl 20 S235JR", "10"), re(12, RE_2, "Flachstahl 50x5 S235JR", "10")), FLACH);

            assertThat(ids(e.positionen())).containsExactly(1L, 12L);
        }

        @Test
        @DisplayName("Mehrere Teillieferungen auf einer Rechnung mit Gesamtmenge")
        void teillieferungenAufEinerRechnung() {
            LieferbelegPosition zweite = new LieferbelegPosition(LieferantDokumentTyp.LIEFERSCHEIN, "LS-2", 1,
                    ware(2L, LS_2, "Flachstahl 50x5 S235JR", "999999", "4"));
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456"), zweite),
                    List.of(re(11, RE, "Flachstahl 50x5 S235JR", "14")), FLACH);

            assertThat(ids(e.positionen())).containsExactly(1L, 11L);
        }
    }

    @Nested
    class Vorschlag {

        @Test
        @DisplayName("Zwei gleich passende Positionen auf dem Lieferschein: nie automatisch")
        void zweiGleiche() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", null), ls(2, "Flachstahl 50x5 S235JR", null)),
                    List.of(re(11, "Flachstahl 50x5 S235JR")), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(e.positionen()).isEmpty();
            assertThat(ids(e.vorschlaege())).containsExactlyInAnyOrder(1L, 2L);
            assertThat(ids(e.moeglicheRechnungspositionen())).containsExactly(11L);
        }

        @Test
        @DisplayName("Zwei gleiche Zeilen auf der Rechnung für zwei Projekte: nie automatisch")
        void zweiGleicheAufDerRechnung() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456")),
                    List.of(re(11, "Flachstahl 50x5 S235JR"), re(12, "Flachstahl 50x5 S235JR")), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(ids(e.positionen())).containsExactly(1L);
            assertThat(ids(e.vorschlaege())).containsExactlyInAnyOrder(11L, 12L);
        }

        @Test
        @DisplayName("Eine Position ist sicher, die andere nicht: Die sichere gilt, die andere wird vorgeschlagen")
        void teilsSicher() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR L=3000", "123456"),
                            ls(2, "Flachstahl 50x5 S235JR L=6000", "123456")),
                    List.of(re(11, "Flachstahl 50x5 S235JR L=3000"), re(12, "Flachstahl 50x5 S235JR L=6000"),
                            re(13, "Flachstahl 50x5 S235JR L=6000")), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(ids(e.positionen())).containsExactlyInAnyOrder(1L, 2L, 11L);
            assertThat(ids(e.vorschlaege())).containsExactlyInAnyOrder(12L, 13L);
            assertThat(ids(e.moeglicheRechnungspositionen())).containsExactlyInAnyOrder(12L, 13L);
        }

        @Test
        @DisplayName("Dieselbe Charge mit anderer Abmessung: Vorschlag statt nichts")
        void gleicheChargeAndereAbmessung() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 60x5 S235JR", "123456")), List.of(), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(ids(e.vorschlaege())).containsExactly(1L);
        }

        @Test
        void nurAehnlich() {
            Ergebnis e = rechne(List.of(), List.of(re(11, "Flachstahl 50x5")), FLACH);

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
        }

        @Test
        @DisplayName("Dieselbe Charge zweimal, aber nur auf der Rechnung: Vorschlag")
        void chargeNurAufDerRechnung() {
            var a = new LieferbelegPosition(LieferantDokumentTyp.RECHNUNG, "RE", 1, ware(11L, RE, "Flachstahl 50x5", "123456", "1"));
            var b = new LieferbelegPosition(LieferantDokumentTyp.RECHNUNG, "RE", 2, ware(12L, RE, "Flachstahl 50x5", "123456", "1"));
            assertThat(rechne(List.of(), List.of(a, b), FLACH).stand()).isEqualTo(Stand.VORSCHLAG);
        }
    }

    @Test
    void nichtsPasst() {
        Ergebnis e = rechne(List.of(ls(1, "Flachstahl 60x5 S235JR", null)), List.of(re(11, "Flachstahl 50x5 S235JR")), FLACH);

        assertThat(e.stand()).isEqualTo(Stand.OFFEN);
        assertThat(e.herkunft()).isNull();
    }

    @Nested
    class VonHand {

        private Entscheidung gewaehlt(LieferbelegPosition... positionen) {
            return new Entscheidung(ZeugnisEntscheidung.POSITIONEN, java.util.Arrays.stream(positionen)
                    .map(p -> new Gewaehlt(p.dokumentId(), 1, 1, p.ware())).toList());
        }

        @Test
        @DisplayName("Von Hand gelöst bleibt gelöst")
        void keine() {
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456")), List.of(), FLACH,
                    new Entscheidung(ZeugnisEntscheidung.KEINE, List.of()));

            assertThat(e.stand()).isEqualTo(Stand.KEINE);
            assertThat(e.herkunft()).isEqualTo(Herkunft.HAND);
            assertThat(e.positionen()).isEmpty();
        }

        @Test
        @DisplayName("Rechnung neu ausgelesen, neue IDs und andere Reihenfolge: Die Wahl bleibt an der Position")
        void nachNeuemAuslesen() {
            Ergebnis e = rechne(List.of(), List.of(re(31, "Rundstahl 20 S235JR"), re(32, "Flachstahl 50x5 S235JR")), FLACH,
                    gewaehlt(re(12, "Rundstahl 20 S235JR")));

            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
            assertThat(e.herkunft()).isEqualTo(Herkunft.HAND);
            assertThat(ids(e.positionen())).containsExactly(31L);
        }

        @Test
        @DisplayName("Zwei gleiche Zeilen: Die gewählte bleibt es über ihren Rang")
        void gleicheZeilen() {
            LieferbelegPosition eins = re(11, "Flachstahl 50x5 S235JR");
            LieferbelegPosition zwei = re(12, "Flachstahl 50x5 S235JR");
            Gewaehlt wahl = new ZeugnisZuordnung(List.of(), true, List.of(eins, zwei)).merke(zwei);
            Ergebnis e = rechne(List.of(), List.of(eins, zwei), FLACH,
                    new Entscheidung(ZeugnisEntscheidung.POSITIONEN, List.of(wahl)));

            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
            assertThat(ids(e.positionen())).containsExactly(12L);
        }

        @Test
        @DisplayName("Nicht mehr eindeutig: Die Wahl wird zum Vorschlag und geht nicht auf eine andere über")
        void nichtMehrEindeutig() {
            LieferbelegPosition alt = re(15, "Flachstahl 50x5 S235JR");
            Ergebnis e = rechne(List.of(), List.of(re(31, RE, "Flachstahl 50x5 S235JR L=3000", "4"),
                    re(32, RE, "Flachstahl 50x5 S235JR L=6000", "6")), FLACH, gewaehlt(alt));

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(e.herkunft()).isEqualTo(Herkunft.HAND);
            assertThat(e.positionen()).isEmpty();
            assertThat(ids(e.vorschlaege())).containsExactlyInAnyOrder(31L, 32L);
        }

        @Test
        @DisplayName("Ist die Position verschwunden, bleibt ein Vorschlag stehen, auch wenn nichts Ähnliches da ist")
        void positionVerschwunden() {
            Ergebnis e = rechne(List.of(), List.of(re(31, "Schrauben M8")), FLACH, gewaehlt(re(15, "Flachstahl 50x5 S235JR")));

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(e.herkunft()).isEqualTo(Herkunft.HAND);
            assertThat(ids(e.moeglicheRechnungspositionen())).as("alle Projekte der Rechnung").containsExactly(31L);
        }

        @Test
        @DisplayName("Eine von zwei gewählten ist weg: Die andere gilt weiter, samt ihrer Rechnungsposition")
        void eineVonZweiVerschwunden() {
            LieferbelegPosition rund = ls(2, "Rundstahl 20 S235JR", null);
            Ergebnis e = rechne(List.of(rund), List.of(re(12, "Rundstahl 20 S235JR"), re(13, "Schrauben M8")), FLACH,
                    gewaehlt(rund, ls(3, "Flachstahl 50x5 S235JR", null)));

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(ids(e.positionen())).containsExactly(2L, 12L);
            assertThat(ids(e.moeglicheRechnungspositionen())).containsExactlyInAnyOrder(12L, 13L);
        }

        @Test
        @DisplayName("War die verlorene Wahl eine Rechnungsposition, rät das Programm keine andere dazu")
        void gewaehlteRechnungspositionVerschwunden() {
            LieferbelegPosition rund = ls(2, "Rundstahl 20 S235JR", null);
            Ergebnis e = rechne(List.of(rund), List.of(re(12, "Rundstahl 20 S235JR")), FLACH,
                    gewaehlt(rund, re(15, "Schrauben M8")));

            assertThat(e.stand()).isEqualTo(Stand.VORSCHLAG);
            assertThat(ids(e.positionen())).containsExactly(2L);
        }

        @Test
        @DisplayName("Nur die Position auf dem Lieferschein gewählt: Die Rechnung folgt von selbst")
        void vomLieferscheinWeiter() {
            LieferbelegPosition gewaehlt = ls(2, "Rundstahl 20 S235JR", null);
            Ergebnis e = rechne(List.of(ls(1, "Flachstahl 50x5 S235JR", "123456"), gewaehlt),
                    List.of(re(11, "Flachstahl 50x5 S235JR"), re(12, "Rundstahl 20 S235JR")), FLACH, gewaehlt(gewaehlt));

            assertThat(ids(e.positionen())).containsExactly(2L, 12L);
            assertThat(e.herkunft()).isEqualTo(Herkunft.HAND);
        }

        @Test
        @DisplayName("Position auf der Rechnung gewählt: Es gilt genau diese")
        void bestaetigterVorschlag() {
            LieferbelegPosition ls = ls(1, "Flachstahl 50x5 S235JR", "123456");
            LieferbelegPosition b = re(12, "Flachstahl 50x5 S235JR");
            List<LieferbelegPosition> rechnung = List.of(re(11, "Flachstahl 50x5 S235JR"), b);
            ZeugnisZuordnung rechner = new ZeugnisZuordnung(List.of(ls), false, rechnung);
            Ergebnis e = rechner.zu(FLACH, new Entscheidung(ZeugnisEntscheidung.POSITIONEN,
                    List.of(rechner.merke(ls), rechner.merke(b))));

            assertThat(e.stand()).isEqualTo(Stand.ZUGEORDNET);
            assertThat(ids(e.positionen())).containsExactly(1L, 12L);
        }
    }
}
