package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.ArbeitsgangStundensatz;
import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.UebernahmeErgebnisDto;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.math.BigDecimal;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Verrechnungslohn: Übernehmen des Stundensatzes in die Arbeitsgänge (inkl. Abteilungs-Aufschläge). */
class VerrechnungslohnUebernehmenTest extends VerrechnungslohnTestAufbau {

    // ==================== uebernehmen() ====================

    /** uebernehmen rechnet selbst (berechne); hier ist das Rechenergebnis vorgegeben. */
    private VerrechnungslohnService mitErgebnis(String verkaufspreis, Map<Long, String> aufschlaege) {
        VerrechnungslohnErgebnisDto ergebnis = new VerrechnungslohnErgebnisDto();
        ergebnis.setJahr(2026);
        ergebnis.setVerkaufspreisProStunde(new BigDecimal(verkaufspreis));
        aufschlaege.forEach((id, euro) -> {
            VerrechnungslohnErgebnisDto.AbteilungVorschlag v = new VerrechnungslohnErgebnisDto.AbteilungVorschlag();
            v.setAbteilungId(id);
            v.setAufschlagEuro(new BigDecimal(euro));
            ergebnis.getAbteilungen().add(v);
        });
        VerrechnungslohnService spy = org.mockito.Mockito.spy(service);
        org.mockito.Mockito.doReturn(ergebnis).when(spy).berechne(2026);
        return spy;
    }

    @Test
    void uebernehmenSetztSatzAufAlleArbeitsgaenge() {
        Abteilung abt = abteilung(10L, "Schweisserei");
        Arbeitsgang ag = new Arbeitsgang();
        ag.setId(100L);
        ag.setBeschreibung("Schweissen");
        ag.setAbteilung(abt);
        when(arbeitsgangRepository.findAll()).thenReturn(List.of(ag));
        when(stundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(100L, 2026))
                .thenReturn(Optional.empty());
        when(stundensatzRepository.save(any(ArbeitsgangStundensatz.class))).thenAnswer(inv -> inv.getArgument(0));

        UebernahmeErgebnisDto ergebnis = mitErgebnis("75.00", Map.of()).uebernehmen(2026);

        assertThat(ergebnis.aktualisierteArbeitsgaenge()).isEqualTo(1);
        assertThat(ergebnis.jahr()).isEqualTo(2026);
        assertThat(ergebnis.satz()).isEqualByComparingTo("75.00");
        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(stundensatzRepository, times(1)).save(captor.capture());
        ArbeitsgangStundensatz saved = captor.getValue();
        assertThat(saved.getJahr()).isEqualTo(2026);
        assertThat(saved.getSatz()).isEqualByComparingTo("75.00");
        assertThat(saved.getArbeitsgang()).isSameAs(ag);
    }

    @Test
    void uebernehmenAddiertGespeichertenAbteilungsAufschlag() {
        Abteilung schweiss = abteilung(10L, "Schweisserei");
        Abteilung schloss = abteilung(20L, "Schlosserei");
        Arbeitsgang ag1 = new Arbeitsgang();
        ag1.setId(100L);
        ag1.setBeschreibung("Schweissen");
        ag1.setAbteilung(schweiss);
        Arbeitsgang ag2 = new Arbeitsgang();
        ag2.setId(200L);
        ag2.setBeschreibung("Bohren");
        ag2.setAbteilung(schloss);
        when(arbeitsgangRepository.findAll()).thenReturn(List.of(ag1, ag2));
        when(stundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(anyLong(), anyInt()))
                .thenReturn(Optional.empty());
        when(stundensatzRepository.save(any(ArbeitsgangStundensatz.class))).thenAnswer(inv -> inv.getArgument(0));

        mitErgebnis("75.00", Map.of(10L, "10.00")).uebernehmen(2026);

        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(stundensatzRepository, times(2)).save(captor.capture());
        List<ArbeitsgangStundensatz> saved = captor.getAllValues();
        assertThat(saved.stream().filter(s -> s.getArbeitsgang().getId().equals(100L)).findFirst().orElseThrow()
                .getSatz()).isEqualByComparingTo("85.00");
        assertThat(saved.stream().filter(s -> s.getArbeitsgang().getId().equals(200L)).findFirst().orElseThrow()
                .getSatz()).isEqualByComparingTo("75.00");
    }

    @Test
    void uebernehmenAktualisiertExistierendenSatzStattNeuAnzulegen() {
        Abteilung abt = abteilung(10L, "Schweisserei");
        Arbeitsgang ag = new Arbeitsgang();
        ag.setId(100L);
        ag.setBeschreibung("Schweissen");
        ag.setAbteilung(abt);
        ArbeitsgangStundensatz vorhanden = new ArbeitsgangStundensatz();
        vorhanden.setId(999L);
        vorhanden.setArbeitsgang(ag);
        vorhanden.setJahr(2026);
        vorhanden.setSatz(new BigDecimal("60.00"));

        when(arbeitsgangRepository.findAll()).thenReturn(List.of(ag));
        when(stundensatzRepository.findAll()).thenReturn(List.of(vorhanden));
        when(stundensatzRepository.save(any(ArbeitsgangStundensatz.class))).thenAnswer(inv -> inv.getArgument(0));

        mitErgebnis("80.00", Map.of()).uebernehmen(2026);

        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(stundensatzRepository).save(captor.capture());
        ArbeitsgangStundensatz saved = captor.getValue();
        // gleicher Eintrag (gleiche ID), neuer Wert
        assertThat(saved.getId()).isEqualTo(999L);
        assertThat(saved.getSatz()).isEqualByComparingTo("80.00");
    }

    @Test
    void berechneVergleichtDieSaetzeDerArbeitsgaenge() {
        Arbeitsgang ag = new Arbeitsgang();
        ag.setId(100L);
        ag.setBeschreibung("Schweissen");
        when(arbeitsgangRepository.findAll()).thenReturn(List.of(ag));
        Mitarbeiter gf = mitarbeiter(5L, "Otto", "Mustermann");
        gf.setBeschaeftigungsart(Beschaeftigungsart.GF_SV_FREI);
        gf.setIstGeschaeftsfuehrer(true);
        gf.setKalkulatorischerLohnMonat(new BigDecimal("5000.00"));
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(gf));

        VerrechnungslohnErgebnisDto dto = service.berechne(Year.now().getValue());

        assertThat(dto.getSatzVergleich()).singleElement().satisfies(v -> {
            assertThat(v.getVorschlag()).isEqualByComparingTo(dto.getVerkaufspreisProStunde());
            assertThat(v.isZuNiedrig()).isTrue();
        });
        assertThat(dto.getAnzahlZuNiedrig()).isEqualTo(1);
    }

    @Test
    void uebernehmenNurErhoehungenLaesstHoehereSaetzeStehen() {
        Arbeitsgang ag = schweissenInAbteilung10();
        ArbeitsgangStundensatz hoeher = new ArbeitsgangStundensatz();
        hoeher.setArbeitsgang(ag);
        hoeher.setJahr(2026);
        hoeher.setSatz(new BigDecimal("95.00"));
        when(stundensatzRepository.findAll()).thenReturn(List.of(hoeher));

        UebernahmeErgebnisDto ergebnis = mitErgebnis("80.00", Map.of()).uebernehmen(2026, true);

        assertThat(ergebnis.aktualisierteArbeitsgaenge()).isZero();
        verify(stundensatzRepository, never()).save(any());
    }

    @Test
    void uebernehmenOhneVerkaufbareStundenWirdAbgelehnt() {
        assertThatThrownBy(() -> mitErgebnis("0.00", Map.of()).uebernehmen(2026))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Es gibt noch keine verkaufbaren Stunden für 2026. Bitte zuerst Arbeitszeiten hinterlegen.");
        verify(stundensatzRepository, never()).save(any(ArbeitsgangStundensatz.class));
    }

    @Test
    void uebernehmenNurMitJahrZwischen2000Und2100() {
        for (Integer jahr : new Integer[]{null, 1999, 2101}) {
            assertThatThrownBy(() -> service.uebernehmen(jahr))
                    .isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("Bitte ein Jahr zwischen 2000 und 2100 angeben.");
        }
        verify(arbeitsgangRepository, never()).findAll();
    }

    // ==================== Regression: uebernehmen ====================

    private Arbeitsgang schweissenInAbteilung10() {
        Abteilung abt = abteilung(10L, "Schweisserei");
        Arbeitsgang ag = new Arbeitsgang();
        ag.setId(100L);
        ag.setBeschreibung("Schweissen");
        ag.setAbteilung(abt);
        when(arbeitsgangRepository.findAll()).thenReturn(List.of(ag));
        return ag;
    }

    @Test
    void uebernehmenLehntAbschlagAbDerDenStundensatzNegativMacht() {
        schweissenInAbteilung10();

        assertThatThrownBy(() -> mitErgebnis("50.00", Map.of(10L, "-60.00")).uebernehmen(2026))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Schweisserei");
        verify(stundensatzRepository, never()).save(any(ArbeitsgangStundensatz.class));
    }

    @Test
    void uebernehmenLehntAbschlagAbDerGenauAufNullFuehrt() {
        // Ein 0-EUR-Stundensatz zerstoert die Kalkulation genauso still wie ein negativer.
        schweissenInAbteilung10();

        assertThatThrownBy(() -> mitErgebnis("50.00", Map.of(10L, "-50.00")).uebernehmen(2026))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Schweisserei");
        verify(stundensatzRepository, never()).save(any(ArbeitsgangStundensatz.class));
    }

    @Test
    void uebernehmenErlaubtAbschlagSolangeDerSatzPositivBleibt() {
        schweissenInAbteilung10();
        when(stundensatzRepository.findTopByArbeitsgangIdAndJahrOrderByIdDesc(100L, 2026))
                .thenReturn(Optional.empty());
        when(stundensatzRepository.save(any(ArbeitsgangStundensatz.class))).thenAnswer(inv -> inv.getArgument(0));

        mitErgebnis("50.00", Map.of(10L, "-15.00")).uebernehmen(2026);

        ArgumentCaptor<ArbeitsgangStundensatz> captor = ArgumentCaptor.forClass(ArbeitsgangStundensatz.class);
        verify(stundensatzRepository).save(captor.capture());
        assertThat(captor.getValue().getSatz()).isEqualByComparingTo("35.00");
    }
}
