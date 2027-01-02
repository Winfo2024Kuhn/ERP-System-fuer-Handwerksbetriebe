package org.example.kalkulationsprogramm.service.zeugnis;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.service.zeugnis.PositionsWiederfinden.Zeile;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Alte Zeilen haben die IDs ab 1, neue ab 101, jeweils in Belegreihenfolge. Nur Dummy-Daten. */
class PositionsWiederfindenTest {

    private static final class Bau {
        private PositionsArt art = PositionsArt.WARE;
        private String nummer;
        private String text;
        private String menge = "10";
        private String einheit = "Stk";
        private String werkstoff;
        private String charge;
        private String abmessung;
        private String einzelpreis = "5.00";
        private String preiseinheit = "Stk";
        private String gesamt = "50.00";

        private Bau(String text, String werkstoff, String abmessung) {
            this.text = text;
            this.werkstoff = werkstoff;
            this.abmessung = abmessung;
        }

        private Bau mit(java.util.function.Consumer<Bau> aenderung) {
            aenderung.accept(this);
            return this;
        }

        private Zeile zeile(long id) {
            return new Zeile(new GespeichertePosition(id, 7L, art, nummer, text, zahl(menge), einheit, werkstoff,
                    charge, abmessung), zahl(einzelpreis), preiseinheit, zahl(gesamt));
        }

        private static BigDecimal zahl(String wert) {
            return wert == null ? null : new BigDecimal(wert);
        }
    }

    private static Bau flach() {
        return new Bau("Flachstahl 50x5 S235JR", "S235JR", "50x5");
    }

    private static Bau rund() {
        return new Bau("Rundstahl 20 S355J2", "S355J2", "20");
    }

    private static Bau fracht() {
        return new Bau("Fracht", null, null).mit(b -> b.art = PositionsArt.NEBENKOSTEN);
    }

    private static List<Zeile> zeilen(long ab, Bau... bauten) {
        List<Zeile> zeilen = new ArrayList<>();
        for (Bau b : bauten) {
            zeilen.add(b.zeile(ab + zeilen.size()));
        }
        return zeilen;
    }

    private static Map<Long, Long> finde(List<Bau> alt, List<Bau> neu) {
        return PositionsWiederfinden.finde(zeilen(1, alt.toArray(Bau[]::new)), zeilen(101, neu.toArray(Bau[]::new)));
    }

    @Nested
    class GleicheZeilen {

        @Test
        void inAndererReihenfolgeUndMitNeuerZeileDavor() {
            assertThat(finde(List.of(flach(), rund(), fracht()),
                    List.of(new Bau("Edelstahl Rundrohr 42,4x2 1.4301", "1.4301", "42,4x2"), rund(), fracht(), flach())))
                    .containsExactlyInAnyOrderEntriesOf(Map.of(1L, 104L, 2L, 102L, 3L, 103L));
        }

        @Test
        void endnullenLeerraumUndGrossschreibungZaehlenNicht() {
            assertThat(finde(List.of(flach()), List.of(flach().mit(b -> {
                b.text = "  FLACHSTAHL  50x5\u00a0S235JR ";
                b.menge = "10.000";
                b.einzelpreis = "5";
                b.gesamt = "50";
                b.einheit = "STK";
                b.charge = " ";
            })))).containsExactly(Map.entry(1L, 101L));
        }

        @Test
        void gleichVieleNachIhremRang() {
            assertThat(finde(List.of(flach(), rund(), flach()), List.of(flach(), flach(), rund())))
                    .containsExactlyInAnyOrderEntriesOf(Map.of(1L, 101L, 3L, 102L, 2L, 103L));
        }

        @Test
        void mehrOderWenigerKeine() {
            assertThat(finde(List.of(flach(), flach()), List.of(flach(), flach(), flach()))).isEmpty();
            assertThat(finde(List.of(flach(), flach()), List.of(flach()))).isEmpty();
            assertThat(finde(List.of(flach()), List.of(flach(), flach()))).isEmpty();
        }

        @Test
        void auchOhneErkennbareMerkmaleBleibtEineAndereAnzahlUnklar() {
            Bau unlesbar = new Bau("?", null, null);
            assertThat(finde(List.of(unlesbar, unlesbar), List.of(unlesbar))).isEmpty();
        }

        @Test
        void nebenkostenMitAndererBetragSindEineAndereZeile() {
            assertThat(finde(List.of(fracht()), List.of(fracht().mit(b -> b.gesamt = "60.00")))).isEmpty();
        }

        @Test
        void wareWirdNieZuNebenkosten() {
            assertThat(finde(List.of(flach()), List.of(flach().mit(b -> b.art = PositionsArt.NEBENKOSTEN)))).isEmpty();
        }
    }

    @Nested
    class AndersGelesenerText {

        @Test
        void eindeutigWirdErkannt() {
            assertThat(finde(List.of(flach(), rund()), List.of(flach().mit(b -> b.text = "Flachstahl 50 x 5 mm S235JR+AR"), rund())))
                    .containsExactlyInAnyOrderEntriesOf(Map.of(1L, 101L, 2L, 102L));
        }

        @Test
        void nurDerEinzelpreisAndersGelesenReichtNoch() {
            assertThat(finde(List.of(flach()), List.of(flach().mit(b -> b.einzelpreis = null))))
                    .containsExactly(Map.entry(1L, 101L));
        }

        @ParameterizedTest
        @ValueSource(strings = {"menge", "einheit", "gesamt", "mengeFehlt", "gesamtFehlt"})
        void mengeEinheitOderPreisAnders(String feld) {
            UnaryOperator<Bau> anders = b -> {
                switch (feld) {
                    case "menge" -> b.menge = "9";
                    case "einheit" -> b.einheit = "m";
                    case "gesamt" -> b.gesamt = "50.01";
                    case "mengeFehlt" -> b.menge = null;
                    default -> b.gesamt = null;
                }
                return b;
            };
            assertThat(finde(List.of(flach()), List.of(anders.apply(flach())))).isEmpty();
            assertThat(finde(List.of(anders.apply(flach())), List.of(flach()))).isEmpty();
        }

        @Test
        void andereChargeIstAndereWare() {
            assertThat(finde(List.of(flach().mit(b -> b.charge = "A1")), List.of(flach().mit(b -> b.charge = "B2"))))
                    .isEmpty();
            assertThat(finde(List.of(flach().mit(b -> b.charge = "471100")),
                    List.of(flach().mit(b -> b.charge = "471199")))).isEmpty();
        }

        @Test
        void zweiKandidatenSindUnklarAuchWennNurEinPreisPasst() {
            Bau kurz = flach().mit(b -> b.text = "Flachstahl 50 x 5 S235JR");
            Bau teurer = flach().mit(b -> {
                b.text = "Flachstahl lang 50x5 S235JR";
                b.gesamt = "99.00";
            });
            assertThat(finde(List.of(flach()), List.of(kurz, teurer))).isEmpty();
            assertThat(finde(List.of(kurz, teurer), List.of(flach()))).isEmpty();
        }

        @Test
        void eineSchonErkannteGleicheZeileMachtEsUnklar() {
            Bau anders = flach().mit(b -> {
                b.gesamt = "20.00";
                b.menge = "4";
            });
            Bau andersGelesen = flach().mit(b -> {
                b.text = "Flachstahl 50 x 5 S235JR";
                b.gesamt = "20.00";
                b.menge = "4";
            });
            assertThat(finde(List.of(flach(), anders), List.of(flach(), andersGelesen)))
                    .containsExactly(Map.entry(1L, 101L));
        }

        @Test
        void auchEinNurAehnlicherKandidatMachtEsUnklar() {
            Bau ohneWerkstoff = new Bau("Flachstahl 50x5", null, "50x5").mit(b -> b.gesamt = "7.00");
            assertThat(finde(List.of(flach()), List.of(flach().mit(b -> b.text = "Flachstahl 50 x 5 S235JR"), ohneWerkstoff)))
                    .isEmpty();
        }

        @Test
        void nurAehnlichReichtNicht() {
            assertThat(finde(List.of(new Bau("Montagewinkel verzinkt gross", null, null)),
                    List.of(new Bau("Montagewinkel verzinkt", null, null)))).isEmpty();
        }
    }

    @Test
    void ohneZeilenNichts() {
        assertThat(finde(List.of(), List.of(flach()))).isEmpty();
        assertThat(finde(List.of(flach()), List.of())).isEmpty();
    }
}
