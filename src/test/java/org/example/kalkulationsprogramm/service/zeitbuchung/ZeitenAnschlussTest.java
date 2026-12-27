package org.example.kalkulationsprogramm.service.zeitbuchung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Mini-Überlappungen unter einer Minute schließen (reine Regel, ohne Spring und Datenbank). */
class ZeitenAnschlussTest {

    private static LocalDateTime um(String zeit) {
        return zeit == null ? null : LocalDateTime.parse("2026-09-01T" + zeit);
    }

    private static Zeitbuchung nachbar(String start, String ende) {
        Zeitbuchung b = new Zeitbuchung();
        b.setStartZeit(um(start));
        b.setEndeZeit(um(ende));
        return b;
    }

    // ==================== Beginn ====================

    @ParameterizedTest(name = "Nachbar endet {0} -> Beginn {1}")
    @CsvSource({
            "16:43:55, 16:43:55",
            "16:43:01, 16:43:01",
            "16:43:59.999, 16:43:59.999",
            // genau eine Minute ist eine echte Überlappung, dazu fragt das Frontend nach
            "16:44:00, 16:43:00",
            "16:50:00, 16:43:00",
            // stößt an oder lässt eine Lücke
            "16:43:00, 16:43:00",
            "16:42:30, 16:43:00" })
    void beginnRutschtAufDasEndeDesNachbarn(String nachbarEnde, String erwartet) {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), um("17:00:00"),
                List.of(nachbar("07:00:00", nachbarEnde)))).isEqualTo(um(erwartet));
    }

    @Test
    void beginnGehtAuchBeiLaufenderEigenerBuchung() {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), null, List.of(nachbar("07:00:00", "16:43:55"))))
                .isEqualTo(um("16:43:55"));
    }

    @Test
    void beginnBleibtOhneNachbarnUndBeiLaufendemNachbarn() {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), null, List.of())).isEqualTo(um("16:43:00"));
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), null, List.of(nachbar("07:00:00", null))))
                .isEqualTo(um("16:43:00"));
    }

    @Test
    void beginnBleibtWennDerNachbarNichtVorherAngefangenHat() {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), um("17:00:00"),
                List.of(nachbar("16:43:00", "16:43:30"), nachbar("16:43:10", "16:43:40"))))
                .isEqualTo(um("16:43:00"));
    }

    @Test
    void beiMehrerenNachbarnZaehltDasSpaetesteEnde() {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), um("17:00:00"),
                List.of(nachbar("07:00:00", "16:43:55"), nachbar("08:00:00", "16:43:20"))))
                .isEqualTo(um("16:43:55"));
    }

    @ParameterizedTest(name = "eigenes Ende {0}")
    @CsvSource({ "16:43:55", "16:43:30" })
    void beginnBleibtWennDasEndeSonstNichtMehrDanachLaege(String ende) {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), um(ende), List.of(nachbar("07:00:00", "16:43:55"))))
                .isEqualTo(um("16:43:00"));
    }

    /** Doppelt gesendet: gleicher Beginn wie beim ersten Mal, damit die Datenbank das Doppel ablehnt. */
    @Test
    void beginnRutschtAuchDorthinWoSchonEineAndereBuchungBeginnt() {
        assertThat(ZeitenAnschluss.beginn(um("16:43:00"), um("17:30:00"),
                List.of(nachbar("07:00:00", "16:43:55"), nachbar("16:43:55", "17:30:00"))))
                .isEqualTo(um("16:43:55"));
    }

    // ==================== Ende ====================

    @ParameterizedTest(name = "Nachbar beginnt {0} -> Ende {1}")
    @CsvSource({
            "11:59:20, 11:59:20",
            "11:59:00.001, 11:59:00.001",
            "11:59:00, 12:00:00",
            "11:30:00, 12:00:00",
            "12:00:00, 12:00:00",
            "12:00:30, 12:00:00" })
    void endeRutschtAufDenBeginnDesNachbarn(String nachbarBeginn, String erwartet) {
        assertThat(ZeitenAnschluss.ende(um("07:00:00"), um("12:00:00"),
                List.of(nachbar(nachbarBeginn, "13:00:00")))).isEqualTo(um(erwartet));
    }

    @Test
    void endeGehtAuchBeiLaufendemNachbarn() {
        assertThat(ZeitenAnschluss.ende(um("07:00:00"), um("12:00:00"), List.of(nachbar("11:59:20", null))))
                .isEqualTo(um("11:59:20"));
    }

    @Test
    void beiMehrerenNachbarnZaehltDerFruehesteBeginn() {
        assertThat(ZeitenAnschluss.ende(um("07:00:00"), um("12:00:00"),
                List.of(nachbar("11:59:50", null), nachbar("11:59:20", "11:59:50"))))
                .isEqualTo(um("11:59:20"));
    }

    @ParameterizedTest(name = "eigener Beginn {0}")
    @CsvSource({ "11:59:20", "11:59:40" })
    void endeBleibtWennDerNachbarNichtNachDemEigenenBeginnAnfaengt(String beginn) {
        assertThat(ZeitenAnschluss.ende(um(beginn), um("12:00:00"), List.of(nachbar("11:59:20", null))))
                .isEqualTo(um("12:00:00"));
    }
}
