package org.example.kalkulationsprogramm.service.kostenstellen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Filter;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Quelle;
import org.example.kalkulationsprogramm.repository.KostenstellenBuchungRepositoryErweiterung.Sortierung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Eingaben der Buchungsliste: Grenzen, Standardwerte und die Meldungen an den Nutzer. */
class KostenstellenBuchungsAnfrageTest {

    private static KostenstellenBuchungsAnfrage anfrage(String jahr, String monat, String suche, String lieferantId,
            String quelle, String sortierung, int page, int size) {
        return KostenstellenBuchungsAnfrage.von(new KostenstellenBuchungsAnfrage.Eingabe(jahr, monat, suche,
                lieferantId, quelle, sortierung), page, size);
    }

    private static void erwarte400(Runnable aufruf, String meldung) {
        assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getReason()).isEqualTo(meldung);
        });
    }

    @Test
    void ohneAngabenGeltenDieStandardwerte() {
        KostenstellenBuchungsAnfrage a = anfrage(null, null, null, null, null, null, 0, 25);

        assertThat(a.sortierung()).isEqualTo(Sortierung.DATUM_AB);
        assertThat(a.seite()).isZero();
        assertThat(a.seitenGroesse()).isEqualTo(25);
        assertThat(a.filter(12L)).isEqualTo(new Filter(12L, null, null, null, null, null));
    }

    @Test
    void alleAngabenLandenImFilter() {
        KostenstellenBuchungsAnfrage a = anfrage("2026", "3", "  Muster  ", "5", "BELEG", "BETRAG_AUF", 2, 50);

        assertThat(a.filter(12L)).isEqualTo(new Filter(12L, 2026, 3, "Muster", 5L, Quelle.BELEG));
        assertThat(a.sortierung()).isEqualTo(Sortierung.BETRAG_AUF);
        assertThat(a.seite()).isEqualTo(2);
        assertThat(a.seitenGroesse()).isEqualTo(50);
        assertThat(anfrage(" ", "", "", " ", " ", "", 0, 25).filter(1L))
                .isEqualTo(new Filter(1L, null, null, null, null, null));
        assertThat(anfrage(null, null, null, null, "LIEFERANTENRECHNUNG", "DATUM_AUF", 0, 25).filter(1L).quelle())
                .isEqualTo(Quelle.LIEFERANTENRECHNUNG);
    }

    @Test
    void seiteUndGroesseWerdenBegrenzt() {
        assertThat(anfrage(null, null, null, null, null, null, -1, 100000))
                .satisfies(a -> {
                    assertThat(a.seite()).isZero();
                    assertThat(a.seitenGroesse()).isEqualTo(100);
                });
        assertThat(anfrage(null, null, null, null, null, null, 3, 0).seitenGroesse()).isEqualTo(1);
        // riesige Seite: begrenzt, und der Versatz läuft nicht über (sonst negativer Offset → Fehler 500)
        assertThat(anfrage(null, null, null, null, null, null, Integer.MAX_VALUE, 100)).satisfies(a -> {
            assertThat(a.seite()).isEqualTo(1_000_000);
            assertThat(a.versatz()).isEqualTo(100_000_000);
        });
        assertThat(anfrage(null, null, null, null, null, null, 2, 25).versatz()).isEqualTo(50);
        assertThat(anfrage(null, null, null, null, null, null, 3, -7).seitenGroesse()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = { "1999", "2101", "-1", "abc", "2026.5", "99999999999999999999",
            "'; DROP TABLE x; --" })
    void ungueltigesJahr(String jahr) {
        erwarte400(() -> anfrage(jahr, null, null, null, null, null, 0, 25),
                "Bitte ein Jahr zwischen 2000 und 2100 wählen.");
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "13", "-1", "abc" })
    void ungueltigerMonat(String monat) {
        erwarte400(() -> anfrage("2026", monat, null, null, null, null, 0, 25),
                "Bitte einen Monat von 1 bis 12 wählen.");
    }

    @Test
    void grenzwerteFuerJahrUndMonat() {
        assertThat(anfrage("2000", "1", null, null, null, null, 0, 25).filter(1L).jahr()).isEqualTo(2000);
        assertThat(anfrage("2100", "12", null, null, null, null, 0, 25).filter(1L).monat()).isEqualTo(12);
    }

    @Test
    void monatOhneJahr() {
        erwarte400(() -> anfrage(null, "3", null, null, null, null, 0, 25), "Bitte zum Monat auch ein Jahr wählen.");
        erwarte400(() -> KostenstellenBuchungsAnfrage.zeitraum(null, "3"), "Bitte zum Monat auch ein Jahr wählen.");
    }

    @Test
    void zeitraumFuerKennzahlen() {
        assertThat(KostenstellenBuchungsAnfrage.zeitraum("2026", "3"))
                .isEqualTo(new KostenstellenBuchungsAnfrage.Zeitraum(2026, 3));
        assertThat(KostenstellenBuchungsAnfrage.zeitraum("2026", null))
                .isEqualTo(new KostenstellenBuchungsAnfrage.Zeitraum(2026, null));
        assertThat(KostenstellenBuchungsAnfrage.zeitraum(null, null))
                .isEqualTo(new KostenstellenBuchungsAnfrage.Zeitraum(null, null));
        erwarte400(() -> KostenstellenBuchungsAnfrage.zeitraum("1999", null),
                "Bitte ein Jahr zwischen 2000 und 2100 wählen.");
        erwarte400(() -> KostenstellenBuchungsAnfrage.zeitraum("2026", "13"),
                "Bitte einen Monat von 1 bis 12 wählen.");
    }

    @Test
    void sucheUnterZweiZeichenWirdIgnoriertUndUeber200Abgelehnt() {
        assertThat(anfrage(null, null, " x ", null, null, null, 0, 25).filter(1L).suche()).isNull();
        assertThat(anfrage(null, null, "xy", null, null, null, 0, 25).filter(1L).suche()).isEqualTo("xy");
        assertThat(anfrage(null, null, "x".repeat(200), null, null, null, 0, 25).filter(1L).suche()).hasSize(200);
        erwarte400(() -> anfrage(null, null, "x".repeat(201), null, null, null, 0, 25),
                "Der Suchbegriff ist zu lang.");
        erwarte400(() -> anfrage(null, null, "x".repeat(10001), null, null, null, 0, 25),
                "Der Suchbegriff ist zu lang.");
        // Sonderzeichen sind erlaubt, sie werden als Text gesucht
        assertThat(anfrage(null, null, "<script>alert(1)</script>", null, null, null, 0, 25).filter(1L).suche())
                .isEqualTo("<script>alert(1)</script>");
    }

    @ParameterizedTest
    @ValueSource(strings = { "0", "-1", "abc", "1.5", "99999999999999999999" })
    void ungueltigerLieferant(String lieferantId) {
        erwarte400(() -> anfrage(null, null, null, lieferantId, null, null, 0, 25),
                "Diesen Lieferanten gibt es nicht.");
    }

    @Test
    void groessteLieferantIdIstErlaubt() {
        assertThat(anfrage(null, null, null, String.valueOf(Long.MAX_VALUE), null, null, 0, 25).filter(1L)
                .lieferantId()).isEqualTo(Long.MAX_VALUE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "LIEFERANT_DOKUMENT", "beleg", "x", "'; DROP TABLE x; --" })
    void unbekannteQuelle(String quelle) {
        erwarte400(() -> anfrage(null, null, null, null, quelle, null, 0, 25), "Diese Auswahl gibt es nicht.");
    }

    @Test
    void unbekannteSortierung() {
        erwarte400(() -> anfrage(null, null, null, null, null, "NAME", 0, 25), "Diese Auswahl gibt es nicht.");
    }
}
