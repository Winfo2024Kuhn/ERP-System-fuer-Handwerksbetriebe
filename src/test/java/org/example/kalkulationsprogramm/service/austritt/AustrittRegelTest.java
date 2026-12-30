package org.example.kalkulationsprogramm.service.austritt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AustrittRegelTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 30);
    private static final LocalDate GESTERN = HEUTE.minusDays(1);

    private static boolean aktiv(boolean gewuenscht, boolean warAktiv, LocalDate bisher, LocalDate neu) {
        return AustrittRegel.aktivNachSpeichern(gewuenscht, warAktiv, bisher, neu, HEUTE);
    }

    @Test
    @DisplayName("Am letzten Tag noch im Betrieb, erst am Tag danach ausgeschieden")
    void grenze() {
        assertThat(AustrittRegel.ausgeschieden(HEUTE, HEUTE)).isFalse();
        assertThat(AustrittRegel.ausgeschieden(GESTERN, HEUTE)).isTrue();
        assertThat(AustrittRegel.ausgeschieden(HEUTE.plusDays(1), HEUTE)).isFalse();
        assertThat(AustrittRegel.ausgeschieden(null, HEUTE)).isFalse();
    }

    @Test
    void ohneOderMitKuenftigemDatumZaehltDerSchalter() {
        assertThat(aktiv(true, true, null, null)).isTrue();
        assertThat(aktiv(false, true, null, null)).isFalse();
        assertThat(aktiv(true, false, null, HEUTE)).isTrue();
        assertThat(aktiv(false, true, null, HEUTE.plusDays(5))).isFalse();
    }

    @Test
    @DisplayName("Neues vergangenes Datum stellt sofort auf nicht aktiv, auch wenn aktiv mitkommt")
    void neuesVergangenesDatum() {
        assertThat(aktiv(true, true, null, GESTERN)).isFalse();
        assertThat(aktiv(true, false, GESTERN.minusDays(3), GESTERN)).isFalse();
        // Datum unverändert, der Tageslauf kam noch nicht dazu
        assertThat(aktiv(true, true, GESTERN, GESTERN)).isFalse();
    }

    @Test
    @DisplayName("Wieder aktiv nur ohne das vergangene Datum")
    void wiederAktiv() {
        assertThatThrownBy(() -> aktiv(true, false, GESTERN, GESTERN)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Das Austrittsdatum ist schon vorbei. Nimm es heraus, um den Mitarbeiter wieder auf aktiv zu stellen.");
        assertThat(aktiv(true, false, GESTERN, null)).isTrue();
        assertThat(aktiv(false, false, GESTERN, GESTERN)).isFalse();
    }

    @Test
    void nichtVorDemEintritt() {
        assertThatThrownBy(() -> AustrittRegel.pruefeZeitraum(HEUTE, GESTERN)).isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Das Austrittsdatum liegt vor dem Eintrittsdatum.");
        AustrittRegel.pruefeZeitraum(HEUTE, HEUTE);
        AustrittRegel.pruefeZeitraum(null, HEUTE);
        AustrittRegel.pruefeZeitraum(HEUTE, null);
    }
}
