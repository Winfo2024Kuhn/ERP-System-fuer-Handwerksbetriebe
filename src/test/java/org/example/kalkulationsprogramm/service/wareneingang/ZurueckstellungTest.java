package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangMangel;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto.Grund;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Aeltere;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Lieferung;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Vorgang;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Zeile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Wann wird eine Rechnung zurückgestellt? Regeln aus docs/WARENEINGANG_BUERO.md, ohne Datenbank. */
class ZurueckstellungTest {

    private static final String ROHR = "Rundrohr 60,3x2,9";
    private static final String FLACH = "Flachstahl 50x5 S235JR 6m";
    private long naechste = 1;

    @Test
    @DisplayName("10 berechnet, 8 angekommen: 2 fehlen")
    void wareFehlt() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("4711", ok(ROHR, "8"))))
                .isEqualTo(new ZurueckgestelltDto(Grund.WARE_FEHLT, "2 Stk " + ROHR + " fehlen (Lieferschein 4711).",
                        4711L));
    }

    @Test
    void einesFehlt() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("4711", ok(ROHR, "9"))).text())
                .isEqualTo("1 Stk " + ROHR + " fehlt (Lieferschein 4711).");
    }

    @Test
    void allesDaOderMehr() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("4711", ok(ROHR, "10")))).isNull();
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("4711", ok(ROHR, "12")))).isNull();
    }

    @Test
    void mehrereLieferungenZaehlenZusammen() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("4711", ok(ROHR, "8")),
                ungeprueft("4712", ok(ROHR, "2")))).isNull();
    }

    @Test
    @DisplayName("Ohne eine einzige Kontrolle gibt es keinen Hinweis")
    void ohneKontrolle() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), ungeprueft("4711", ok(ROHR, "1")))).isNull();
        assertThat(pruefe(rechnung(ware(ROHR, "10")))).isNull();
    }

    @Test
    @DisplayName("Mail und Papier desselben Lieferscheins zählen einmal; die kontrollierte Fassung gilt")
    void gleicheNummerEinmal() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), ungeprueft("LS 1", ok(ROHR, "10")),
                kontrolliert(" ls 1 ", ok(ROHR, "8"))).grund()).isEqualTo(Grund.WARE_FEHLT);
    }

    @Test
    @DisplayName("Andere Einheit, unlesbare Menge, fremder Text: Das Programm rät nicht")
    void nichtRaten() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")),
                kontrolliert("1", new Zeile(position(ROHR, "3", "m"), null, false)))).isNull();
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("1", ok(ROHR, null)))).isNull();
        assertThat(pruefe(rechnung(ware(ROHR, null)), kontrolliert("1", ok(ROHR, "3")))).isNull();
        assertThat(pruefe(rechnung(ware(ROHR, "10")), kontrolliert("1", ok("Senkkopfschraube M8", "3")))).isNull();
    }

    @Test
    @DisplayName("Unsicher zugeordnet (50x5 gegen 60x5): kein Grund, auch wenn eine zweite Zeile sicher passt")
    void unsicher() {
        assertThat(pruefe(rechnung(ware(FLACH, "10")), kontrolliert("1", ok("Flachstahl 60x5 S235JR 6m", "3"))))
                .isNull();
    }

    @Test
    @DisplayName("Ältere Teilrechnung geht ab: 8 und 2 geliefert, 8 schon berechnet, jetzt 2")
    void teilrechnungBleibtFrei() {
        Lieferung eins = kontrolliert("1", ok(ROHR, "8"));
        Lieferung zwei = kontrolliert("2", ok(ROHR, "2"));
        Aeltere aeltere = new Aeltere(rechnung(ware(ROHR, "8")), List.of("1", "2"));
        assertThat(Zurueckstellung.pruefe(new Vorgang(rechnung(ware(ROHR, "2")), false, List.of(eins, zwei), List.of(),
                List.of("1", "2"), List.of(aeltere), null, false))).isEmpty();
        assertThat(Zurueckstellung.pruefe(new Vorgang(rechnung(ware(ROHR, "2")), false, List.of(eins), List.of(),
                List.of("1"), List.of(new Aeltere(aeltere.rechnung(), List.of("1"))), null, false))).get()
                .extracting(ZurueckgestelltDto::text)
                .isEqualTo("2 Stk " + ROHR + " fehlen (Lieferschein 1).");
    }

    @Test
    void offeneReklamation() {
        ZurueckgestelltDto grund = pruefe(rechnung(ware(ROHR, "10")),
                reklamiert("4711", mangel(ROHR, "10", WareneingangMangel.BESCHAEDIGT)));

        assertThat(grund).isEqualTo(new ZurueckgestelltDto(Grund.REKLAMATION_OFFEN,
                "Reklamation offen: " + ROHR + ", beschädigt (Lieferschein 4711).", 4711L));
    }

    @Test
    void mehrereMaengelWerdenGezaehlt() {
        assertThat(pruefe(rechnung(ware(ROHR, "10")), reklamiert("4711",
                mangel(ROHR, "8", WareneingangMangel.MENGE_FALSCH), mangel(FLACH, "1", WareneingangMangel.FALSCHE_WARE)))
                .text()).isEqualTo("Reklamation offen: " + ROHR + ", falsche Menge und 1 weitere Position "
                + "(Lieferschein 4711).");
    }

    @Test
    @DisplayName("Nur über die Bestellung verbunden: Die Reklamation zählt nur, wenn sie Ware dieser Rechnung betrifft")
    void reklamationUeberDieBestellung() {
        Lieferung lieferung = reklamiert("1", mangel(ROHR, "8", WareneingangMangel.MENGE_FALSCH), ok(FLACH, "5"));

        assertThat(ueberBestellung(rechnung(ware(FLACH, "5")), lieferung)).isNull();
        assertThat(ueberBestellung(rechnung(ware(ROHR, "8")), lieferung).grund()).isEqualTo(Grund.REKLAMATION_OFFEN);
        // Auch ein unsicherer Treffer zählt hier: lieber einmal zu viel nachsehen.
        assertThat(ueberBestellung(rechnung(ware("Flachstahl 60x5 S235JR 6m", "8")),
                reklamiert("1", mangel(FLACH, "8", WareneingangMangel.MENGE_FALSCH))).grund())
                .isEqualTo(Grund.REKLAMATION_OFFEN);
        assertThat(pruefe(rechnung(ware(FLACH, "5")), lieferung).grund()).isEqualTo(Grund.REKLAMATION_OFFEN);
    }

    @Test
    @DisplayName("Geklärter Mangel: Die Position zählt nicht mehr, eine andere fehlende schon")
    void geklaerterMangel() {
        Lieferung geklaert = new Lieferung(1L, "1", true, false,
                List.of(mangel(ROHR, "8", WareneingangMangel.MENGE_FALSCH), ok(FLACH, "5"))).geklaert();

        assertThat(pruefe(rechnung(ware(ROHR, "10"), ware(FLACH, "5")), geklaert)).isNull();
        assertThat(pruefe(rechnung(ware(ROHR, "10"), ware(FLACH, "6")), geklaert).text())
                .startsWith("1 Stk " + FLACH);
    }

    @Test
    @DisplayName("Ein Mangel geklärt, ein neuer offen: Nur der offene hält auf und steht im Grund")
    void geklaertUndOffenAnEinerLieferung() {
        Lieferung beides = reklamiert("1", new Zeile(ware(ROHR, "8"), WareneingangMangel.MENGE_FALSCH, false),
                mangel(FLACH, "5", WareneingangMangel.BESCHAEDIGT));

        assertThat(pruefe(rechnung(ware(ROHR, "10")), beides).text())
                .isEqualTo("Reklamation offen: " + FLACH + ", beschädigt (Lieferschein 1).");
        assertThat(ueberBestellung(rechnung(ware(ROHR, "10")), beides)).as("Rohre sind geklärt").isNull();
    }

    @Test
    @DisplayName("Annahme „Reklamation geklärt“: frei, außer es gibt noch einen anderen Grund")
    void freiNachKlaerung() {
        Lieferung eins = reklamiert("1", mangel(ROHR, "8", WareneingangMangel.MENGE_FALSCH), ok(FLACH, "4"));
        Lieferung zwei = reklamiert("2", mangel(FLACH, "1", WareneingangMangel.BESCHAEDIGT));

        assertThat(Zurueckstellung.pruefe(vorgang(rechnung(ware(ROHR, "10")), eins).ohneReklamation(1L))).isEmpty();
        assertThat(Zurueckstellung.pruefe(vorgang(rechnung(ware(ROHR, "10")), eins, zwei).ohneReklamation(1L)))
                .get().extracting(ZurueckgestelltDto::lieferungId).isEqualTo(2L);
        assertThat(Zurueckstellung.pruefe(vorgang(rechnung(ware(ROHR, "10"), ware(FLACH, "5")), eins)
                .ohneReklamation(1L))).get().extracting(ZurueckgestelltDto::grund).isEqualTo(Grund.WARE_FEHLT);
    }

    @Test
    @DisplayName("Fracht und Zuschläge kommen nicht auf der Palette an")
    void nurWare() {
        GespeichertePosition fracht = new GespeichertePosition(99L, 1L, PositionsArt.NEBENKOSTEN, null, "Fracht",
                new BigDecimal("1"), "Stk", null, null, null);
        assertThat(pruefe(List.of(fracht), kontrolliert("1", ok("Fracht", "0")))).isNull();
    }

    @Test
    @DisplayName("Rechnung mit Gutschrift: Fehlende Ware hält nicht auf, eine offene Reklamation schon")
    void selbstGutgeschrieben() {
        assertThat(gutgeschrieben(kontrolliert("1", ok(ROHR, "8")))).isEmpty();
        assertThat(gutgeschrieben(reklamiert("1", mangel(ROHR, "8", WareneingangMangel.MENGE_FALSCH)))).get()
                .extracting(ZurueckgestelltDto::grund).isEqualTo(Grund.REKLAMATION_OFFEN);
    }

    private Optional<ZurueckgestelltDto> gutgeschrieben(Lieferung lieferung) {
        return Zurueckstellung.pruefe(new Vorgang(rechnung(ware(ROHR, "10")), true, List.of(lieferung), List.of(),
                List.of("1"), List.of(), null, true));
    }

    private static ZurueckgestelltDto pruefe(List<GespeichertePosition> rechnung, Lieferung... lieferungen) {
        return Zurueckstellung.pruefe(vorgang(rechnung, lieferungen)).orElse(null);
    }

    private static ZurueckgestelltDto ueberBestellung(List<GespeichertePosition> rechnung, Lieferung... lieferungen) {
        return Zurueckstellung.pruefe(vorgang(false, rechnung, lieferungen)).orElse(null);
    }

    private static Vorgang vorgang(List<GespeichertePosition> rechnung, Lieferung... lieferungen) {
        return vorgang(true, rechnung, lieferungen);
    }

    /** Alle genannten Lieferungen zählen für die Rechnung. */
    private static Vorgang vorgang(boolean direkt, List<GespeichertePosition> rechnung, Lieferung... lieferungen) {
        return new Vorgang(rechnung, direkt, Arrays.asList(lieferungen), List.of(), Arrays.stream(lieferungen)
                .map(l -> Belegnetz.nummernSchluessel(l.nummer(), l.id())).distinct().toList(), List.of(), null, false);
    }

    private static List<GespeichertePosition> rechnung(GespeichertePosition... zeilen) {
        return new ArrayList<>(Arrays.asList(zeilen));
    }

    private static Lieferung kontrolliert(String nummer, Zeile... zeilen) {
        return new Lieferung(id(nummer), nummer, true, false, List.of(zeilen));
    }

    private static Lieferung ungeprueft(String nummer, Zeile... zeilen) {
        return new Lieferung(id(nummer) + 5000, nummer, false, false, List.of(zeilen));
    }

    private static Lieferung reklamiert(String nummer, Zeile... zeilen) {
        return new Lieferung(id(nummer), nummer, true, true, List.of(zeilen));
    }

    private static long id(String nummer) {
        return Long.parseLong(nummer.replaceAll("\\D", ""));
    }

    private Zeile ok(String text, String menge) {
        return new Zeile(ware(text, menge), null, false);
    }

    private Zeile mangel(String text, String menge, WareneingangMangel mangel) {
        return new Zeile(ware(text, menge), mangel, true);
    }

    private GespeichertePosition ware(String text, String menge) {
        return position(text, menge, "Stk");
    }

    private GespeichertePosition position(String text, String menge, String einheit) {
        return new GespeichertePosition(naechste++, 1L, PositionsArt.WARE, null, text,
                menge == null ? null : new BigDecimal(menge), einheit, null, null, null);
    }
}
