package org.example.kalkulationsprogramm.service.terminkalender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.SichtBereich;
import org.example.kalkulationsprogramm.domain.Sichtregel;
import org.example.kalkulationsprogramm.dto.kalender.AnfrageFristDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderEinstellungenDto;
import org.example.kalkulationsprogramm.dto.kalender.KalenderSichtregelDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.service.sichtregel.SichtregelVerwaltung;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class KalenderEinstellungServiceTest {

    private static final LocalDate HEUTE = LocalDate.of(2026, 12, 14);

    @Mock
    private AnfrageAntwortFrist antwortFrist;
    @Mock
    private SichtregelVerwaltung sichtregelVerwaltung;

    private KalenderEinstellungService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(HEUTE.atStartOfDay(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault());
        service = new KalenderEinstellungService(antwortFrist, sichtregelVerwaltung, clock);
    }

    private static Sichtregel regel(SichtBereich bereich, boolean nur, Long... ids) {
        Sichtregel r = new Sichtregel(bereich);
        r.setNurAbteilungen(nur);
        r.setAbteilungIds(Set.of(ids));
        return r;
    }

    private void gespeicherteRegeln() {
        Map<SichtBereich, Sichtregel> regeln = new EnumMap<>(SichtBereich.class);
        for (SichtBereich b : SichtBereich.values()) {
            regeln.put(b, regel(b, false));
        }
        regeln.put(SichtBereich.KALENDER_KRANKHEIT, regel(SichtBereich.KALENDER_KRANKHEIT, true, 5L, 2L));
        when(sichtregelVerwaltung.lade(anyCollection())).thenReturn(regeln);
    }

    @Test
    void lese_liefertFristUndAlleFuenfArtenInFesterReihenfolge() {
        when(antwortFrist.einstellung()).thenReturn(new AnfrageFristEinstellung(true, 3, 4));
        gespeicherteRegeln();

        KalenderEinstellungenDto dto = service.lese();

        assertThat(dto.anfrageFrist()).isEqualTo(new AnfrageFristDto(true, 3, 4));
        assertThat(dto.sichtregeln()).extracting(KalenderSichtregelDto::art).containsExactly("URLAUB", "KRANKHEIT",
                "FORTBILDUNG_ZEITAUSGLEICH", "GEBURTSTAG_MITARBEITER", "GEBURTSTAG_KONTAKTE");
        assertThat(dto.sichtregeln().get(1).nurAbteilungen()).isTrue();
        assertThat(dto.sichtregeln().get(1).abteilungIds()).containsExactly(2L, 5L);
        assertThat(dto.sichtregeln().get(0).abteilungIds()).isEmpty();
    }

    @Test
    void speichere_schreibtFristUndRegeln() {
        when(antwortFrist.einstellung()).thenReturn(new AnfrageFristEinstellung(false, 2, 5));
        gespeicherteRegeln();

        service.speichere(new KalenderEinstellungenDto(new AnfrageFristDto(false, 2, 5), List.of(
                new KalenderSichtregelDto("KRANKHEIT", true, List.of(5L, 2L)),
                new KalenderSichtregelDto("URLAUB", false, List.of(9L)))));

        verify(antwortFrist).speichere(new AnfrageFristEinstellung(false, 2, 5));
        verify(sichtregelVerwaltung).speichere(SichtBereich.KALENDER_KRANKHEIT, true, List.of(5L, 2L));
        verify(sichtregelVerwaltung).speichere(SichtBereich.KALENDER_URLAUB, false, List.of(9L));
    }

    @Test
    void speichere_fehlendeFristWerte_400() {
        assertThatThrownBy(() -> service.speichere(new KalenderEinstellungenDto(
                new AnfrageFristDto(true, null, 4), List.of())))
                .isInstanceOf(UngueltigeEingabeException.class)
                .hasMessage("Die Frist muss zwischen 1 und 30 Werktagen liegen.");
        verify(sichtregelVerwaltung, never()).speichere(any(), anyBoolean(), any());
    }

    @Test
    void speichere_unbekannteArt_400_ohneEtwasZuSpeichern() {
        for (String art : new String[] { "LOHN", "'; DROP TABLE sichtregel; --", "<script>alert(1)</script>", null }) {
            assertThatThrownBy(() -> service.speichere(new KalenderEinstellungenDto(new AnfrageFristDto(true, 3, 4),
                    List.of(new KalenderSichtregelDto("URLAUB", false, List.of()),
                            new KalenderSichtregelDto(art, false, List.of())))))
                    .isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Unbekannte Art im Kalender.");
        }
        verify(sichtregelVerwaltung, never()).speichere(any(), anyBoolean(), any());
        verify(antwortFrist, never()).speichere(any());
    }

    @Test
    void vorschau_ohneWert_nimmtDieGespeicherteFrist() {
        when(antwortFrist.datumFuer(HEUTE)).thenReturn(LocalDate.of(2026, 12, 18));
        assertThat(service.vorschau(null).beispielDatum()).isEqualTo(LocalDate.of(2026, 12, 18));
    }

    @Test
    void vorschau_mitWert_rechnetMitDiesemWert() {
        when(antwortFrist.datumFuer(HEUTE, 2)).thenReturn(LocalDate.of(2026, 12, 16));
        assertThat(service.vorschau(2).beispielDatum()).isEqualTo(LocalDate.of(2026, 12, 16));
    }
}
