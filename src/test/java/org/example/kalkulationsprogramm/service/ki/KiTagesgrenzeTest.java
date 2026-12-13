package org.example.kalkulationsprogramm.service.ki;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.dto.Ki.KiEinstellungenDto;
import org.example.kalkulationsprogramm.repository.KiTagesverbrauchRepository;
import org.junit.jupiter.api.Test;

/** Tagesgrenze für KI-Aufrufe: nur für die Spam-Prüfung, 0–5000, Zähler je Tag. */
class KiTagesgrenzeTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 13);
    private static final String SCHLUESSEL = "ai.funktion.spam_pruefung.tageslimit";

    private final EinstellungenImSpeicher speicher = new EinstellungenImSpeicher();
    private final KiTagesverbrauchRepository verbrauch = mock(KiTagesverbrauchRepository.class);
    private final Clock uhr = Clock.fixed(Instant.parse("2026-12-13T10:00:00Z"), BERLIN);
    private final KiTagesgrenze grenze = new KiTagesgrenze(speicher.settings, verbrauch, uhr);

    @Test
    void ohneEinstellungGilt200() {
        assertThat(grenze.tageslimit(KiFunktion.SPAM_PRUEFUNG)).isEqualTo(200);
    }

    @Test
    void andereFunktionenHabenKeineGrenze() {
        assertThat(grenze.tageslimit(KiFunktion.DOKUMENT_ANALYSE)).isNull();
        assertThat(grenze.heuteVerbraucht(KiFunktion.DOKUMENT_ANALYSE)).isNull();
    }

    @Test
    void kaputterGespeicherterWertGiltAlsStandard() {
        speicher.werte.put(SCHLUESSEL, "viel");
        assertThat(grenze.tageslimit(KiFunktion.SPAM_PRUEFUNG)).isEqualTo(200);
        speicher.werte.put(SCHLUESSEL, "99999");
        assertThat(grenze.tageslimit(KiFunktion.SPAM_PRUEFUNG)).isEqualTo(200);
    }

    @Test
    void speichertGueltigeGrenze() {
        grenze.setzeTageslimit(KiFunktion.SPAM_PRUEFUNG, 0);
        assertThat(grenze.tageslimit(KiFunktion.SPAM_PRUEFUNG)).isZero();
        grenze.setzeTageslimit(KiFunktion.SPAM_PRUEFUNG, 5000);
        assertThat(speicher.werte).containsEntry(SCHLUESSEL, "5000");
    }

    @Test
    void ungueltigeGrenzeWirdAbgewiesen() {
        for (Integer falsch : new Integer[] { null, -1, 5001, Integer.MAX_VALUE }) {
            assertThatThrownBy(() -> grenze.setzeTageslimit(KiFunktion.SPAM_PRUEFUNG, falsch))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Bitte eine ganze Zahl zwischen 0 und 5000 eingeben.");
        }
        verify(speicher.settings, never()).save(anyString(), any(), any());
    }

    @Test
    void grenzeNurFuerFunktionenMitGrenze() {
        assertThatThrownBy(() -> grenze.setzeTageslimit(KiFunktion.BWA_AUSLESEN, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Für diese Funktion gibt es keine Tagesgrenze.");
    }

    @Test
    void reserviertMitDemDatumInDeutschland() {
        when(verbrauch.reserviere("SPAM_PRUEFUNG", HEUTE, 200)).thenReturn(true);
        assertThat(grenze.reserviere(KiFunktion.SPAM_PRUEFUNG)).isTrue();
    }

    @Test
    void grenzeNullReserviertNie() {
        speicher.werte.put(SCHLUESSEL, "0");
        assertThat(grenze.reserviere(KiFunktion.SPAM_PRUEFUNG)).isFalse();
        verify(verbrauch, never()).reserviere(anyString(), any(), anyInt());
    }

    @Test
    void heuteVerbrauchtLiestDenZaehler() {
        when(verbrauch.anzahlAm("SPAM_PRUEFUNG", HEUTE)).thenReturn(Optional.of(17));
        assertThat(grenze.heuteVerbraucht(KiFunktion.SPAM_PRUEFUNG)).isEqualTo(17);
        when(verbrauch.anzahlAm("SPAM_PRUEFUNG", HEUTE)).thenReturn(Optional.empty());
        assertThat(grenze.heuteVerbraucht(KiFunktion.SPAM_PRUEFUNG)).isZero();
    }

    @Test
    void verbrauchDerLetztenTageZaehltHeuteMit() {
        when(verbrauch.summeAb("SPAM_PRUEFUNG", HEUTE.minusDays(29))).thenReturn(42L);
        assertThat(grenze.verbrauchDerLetztenTage(KiFunktion.SPAM_PRUEFUNG, 30)).isEqualTo(42L);
    }

    @Test
    void ergaenztNurDieSpamPruefung() {
        when(verbrauch.anzahlAm("SPAM_PRUEFUNG", HEUTE)).thenReturn(Optional.of(3));
        KiEinstellungenDto roh = new KiEinstellungenDto("MISTRAL", true, true, List.of(), List.of(
                funktion("SPAM_PRUEFUNG"), funktion("DOKUMENT_ANALYSE"), funktion("GIBT_ES_NICHT_MEHR")));

        KiEinstellungenDto ergaenzt = grenze.ergaenze(roh);

        assertThat(ergaenzt.funktionen().get(0).tageslimit()).isEqualTo(200);
        assertThat(ergaenzt.funktionen().get(0).heuteVerbraucht()).isEqualTo(3);
        assertThat(ergaenzt.funktionen().get(1).tageslimit()).isNull();
        assertThat(ergaenzt.funktionen().get(1).heuteVerbraucht()).isNull();
        assertThat(ergaenzt.funktionen().get(2).tageslimit()).isNull();
        assertThat(ergaenzt.anbieter()).isEqualTo("MISTRAL");
    }

    private static KiEinstellungenDto.Funktion funktion(String name) {
        return new KiEinstellungenDto.Funktion(name, name, List.of("TEXT"), "AUS", null, null, null, null, null,
                false, true, null, null);
    }
}
