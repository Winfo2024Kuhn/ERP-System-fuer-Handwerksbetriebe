package org.example.kalkulationsprogramm.service.nummern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AnfrageNummernTest {

    private final TestNummern t = new TestNummern();

    private static NummernRegelWerte regel(String muster, NummernZaehlbereich je) {
        return new NummernRegelWerte(NummernBereich.ANFRAGE, NummernFormat.MUSTER, muster, "AN-", "-BS", NummernZeitraum.JAHR, je,
                1, false, Map.of());
    }

    @Test
    void ausgeliefertBekommtEineAnfrageKeineNummer() {
        Anfrage anfrage = new Anfrage();
        t.anfrageNummern.vergib(anfrage);
        assertThat(anfrage.getAnfragenummer()).isNull();
    }

    @Test
    void mitMusterNachAnlagedatumUndUeberspringtVergebene() {
        t.regel(regel("{JJJJ}-{NR:3}", NummernZaehlbereich.BETRIEB));
        when(t.anfrageRepository.existsByAnfragenummer("AN-2025-001-BS")).thenReturn(true);
        Anfrage anfrage = new Anfrage();
        anfrage.setAnlegedatum(LocalDate.of(2025, 2, 3));
        t.anfrageNummern.speichereMitNummer(anfrage, a -> { });
        assertThat(anfrage.getAnfragenummer()).isEqualTo("AN-2025-002-BS");
        verify(t.anfrageRepository).save(anfrage);
    }

    @Test
    void imBueroFehltDerKundeMitMeldung() {
        t.regel(regel("{JJJJ}-{KN}-{NR}", NummernZaehlbereich.KUNDE));
        assertThatThrownBy(() -> t.anfrageNummern.vergib(new Anfrage())).isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Bitte zuerst einen Kunden auswählen.");
    }

    @Test
    void webseitenFormularScheitertNieAnDerNummer() {
        t.regel(regel("{JJJJ}-{KN}-{NR}", NummernZaehlbereich.KUNDE));
        Anfrage anfrage = new Anfrage();
        Kunde kunde = new Kunde();
        kunde.setId(3L);
        kunde.setKundennummer("  ");
        anfrage.setKunde(kunde);
        assertThatCode(() -> t.anfrageNummern.vergibWennMoeglich(anfrage)).doesNotThrowAnyException();
        assertThat(anfrage.getAnfragenummer()).isNull();
        kunde.setKundennummer("1042");
        t.anfrageNummern.vergibWennMoeglich(anfrage);
        assertThat(anfrage.getAnfragenummer()).isEqualTo("AN-2026-1042-1-BS");
    }
}
