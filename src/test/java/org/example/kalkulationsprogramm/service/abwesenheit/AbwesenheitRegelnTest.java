package org.example.kalkulationsprogramm.service.abwesenheit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.BIS;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.HEUTE;
import static org.example.kalkulationsprogramm.service.abwesenheit.AbwesenheitTestdaten.VON;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitStatus;
import org.example.kalkulationsprogramm.dto.abwesenheit.PostfachHinweis;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Status, Prüfung der Eingaben und die Frage, welches Postfach automatisch antwortet – ohne Datenbank. */
class AbwesenheitRegelnTest {

    @ParameterizedTest
    @CsvSource({
            "true,  2026-12-01, 2026-12-01, AKTIV",      // nur heute, der letzte Tag zählt ganz mit
            "true,  2026-11-20, 2026-12-01, AKTIV",
            "true,  2026-12-02, 2026-12-05, GEPLANT",
            "false, 2026-12-02, 2026-12-05, AUS",
            "false, 2026-11-20, 2026-12-05, AUS",
            "true,  2026-11-20, 2026-11-30, ABGELAUFEN",
            "false, 2026-11-20, 2026-11-30, ABGELAUFEN" })
    void status(boolean aktiv, LocalDate von, LocalDate bis, AbwesenheitStatus erwartet) {
        assertThat(AbwesenheitStatus.von(aktiv, von, bis, HEUTE)).isEqualTo(erwartet);
    }

    private static AbwesenheitSpeichern eingabe(LocalDate von, LocalDate bis, boolean aktiv, String betreff, String nachricht) {
        return new AbwesenheitSpeichern(null, von, bis, aktiv, betreff, nachricht, false);
    }

    private static void abgelehnt(AbwesenheitSpeichern eingabe, String meldung) {
        assertThatThrownBy(() -> AbwesenheitPruefung.pruefe(eingabe, HEUTE)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage(meldung);
    }

    @Test
    void pruefungZeitraum() {
        String ohneDatum = "Bitte gib an, von wann bis wann du abwesend bist.";
        abgelehnt(null, ohneDatum);
        abgelehnt(eingabe(null, BIS, true, null, "Text"), ohneDatum);
        abgelehnt(eingabe(VON, null, true, null, "Text"), ohneDatum);
        abgelehnt(eingabe(BIS, VON, true, null, "Text"), "Das Ende liegt vor dem Beginn. Bitte prüf die Daten.");
        abgelehnt(eingabe(LocalDate.of(20, 1, 1), BIS, true, null, "Text"), "Das Jahr stimmt nicht. Bitte prüf die Daten.");
        abgelehnt(eingabe(VON, LocalDate.of(20261, 1, 1), true, null, "Text"), "Das Jahr stimmt nicht. Bitte prüf die Daten.");
    }

    @Test
    @DisplayName("Vorbei ist nur eingeschaltet ein Fehler; Ende heute geht")
    void pruefungVorbei() {
        LocalDate gestern = HEUTE.minusDays(1);
        abgelehnt(eingabe(gestern, gestern, true, null, "Text"),
                "Dieser Zeitraum ist schon vorbei. Bitte wähl ein Ende ab heute.");
        assertThatCode(() -> AbwesenheitPruefung.pruefe(eingabe(gestern, gestern, false, null, "Text"), HEUTE))
                .doesNotThrowAnyException();
        assertThatCode(() -> AbwesenheitPruefung.pruefe(eingabe(gestern, HEUTE, true, null, "Text"), HEUTE))
                .doesNotThrowAnyException();
    }

    @Test
    void pruefungTexte() {
        abgelehnt(eingabe(VON, BIS, true, null, "<p> </p>"), "Bitte schreib eine Nachricht.");
        abgelehnt(eingabe(VON, BIS, true, "x".repeat(301), "Text"), "Der Betreff ist zu lang (höchstens 300 Zeichen).");
        abgelehnt(eingabe(VON, BIS, true, null, "x".repeat(100_001)), "Die Nachricht ist zu lang (höchstens 100.000 Zeichen).");
        assertThatCode(() -> AbwesenheitPruefung.pruefe(eingabe(VON, BIS, true, "x".repeat(300), "x".repeat(100_000)), HEUTE))
                .doesNotThrowAnyException();
    }

    @Test
    void titel() {
        assertThat(AbwesenheitPruefung.titel("  ", "Firmenurlaub")).isEqualTo("Firmenurlaub");
        assertThat(AbwesenheitPruefung.titel(null, "Abwesenheit")).isEqualTo("Abwesenheit");
        assertThat(AbwesenheitPruefung.titel(" Betriebsferien ", "x")).isEqualTo("Betriebsferien");
        assertThatThrownBy(() -> AbwesenheitPruefung.titel("x".repeat(201), "x")).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Der Titel ist zu lang (höchstens 200 Zeichen).");
    }

    @Test
    @DisplayName("Aus, auslaufend und reines Rechnungspostfach antworten nicht")
    void postfachHinweis() {
        EmailAbsender p = AbwesenheitTestdaten.postfach("max@mustermann.example");
        assertThat(AbwesenheitPostfach.hinweis(null)).isEqualTo(PostfachHinweis.KEIN_POSTFACH);
        assertThat(AbwesenheitPostfach.hinweis(p)).isNull();
        p.setFuerGeschaeftsdokumente(true);
        assertThat(AbwesenheitPostfach.hinweis(p)).isEqualTo(PostfachHinweis.ANTWORTET_NICHT);
        p.setHauptpostfach(true);
        assertThat(AbwesenheitPostfach.hinweis(p)).isNull();
        p.setLaeuftAus(true);
        assertThat(AbwesenheitPostfach.antwortetAutomatisch(p)).isFalse();
        p.setLaeuftAus(false);
        p.setAktiv(false);
        assertThat(AbwesenheitPostfach.antwortetAutomatisch(p)).isFalse();
    }
}
