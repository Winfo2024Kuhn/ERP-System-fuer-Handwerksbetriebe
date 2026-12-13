package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Der Anzeigename des Absenders ist fremde Eingabe: bereinigt und begrenzt gespeichert. */
class AbsenderAnzeigenameTest {

    @Test
    void entferntSteuerzeichenUndLeerraumAmRand() {
        assertThat(AbsenderAnzeigename.bereinige("  Max\u0000 Muster\u0007mann\r\n ")).isEqualTo("Max Mustermann");
        assertThat(AbsenderAnzeigename.bereinige("Max\tMustermann")).isEqualTo("Max Mustermann");
    }

    @Test
    void leerWirdNull() {
        assertThat(AbsenderAnzeigename.bereinige(null)).isNull();
        assertThat(AbsenderAnzeigename.bereinige(" \u0000 ")).isNull();
    }

    @Test
    void kuerztAufHoechstlaenge() {
        String lang = "x".repeat(5_000);
        assertThat(AbsenderAnzeigename.bereinige(lang)).hasSize(AbsenderAnzeigename.MAX_LAENGE);
    }

    @Test
    void htmlBleibtTextUndWirdNichtAusgefuehrt() {
        // Der Name wird als Text gespeichert und nur als Text ausgeliefert; hier geht es um die Länge.
        assertThat(AbsenderAnzeigename.bereinige("<script>alert(1)</script>"))
                .isEqualTo("<script>alert(1)</script>");
    }
}
