package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentPositionenDto.PositionsZiel;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Im Dialog sind die Beträge einer Gutschrift positiv, gespeichert werden sie als Minderung. */
@ExtendWith(MockitoExtension.class)
class GutschriftBetraegeTest {

    @Mock private LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;
    @Mock private LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    @Mock private LieferantDokumentPositionRepository positionRepository;
    @Mock private ProjektRepository projektRepository;
    @InjectMocks private LieferantDokumentZuordnungService service;
    @Captor private ArgumentCaptor<List<LieferantDokumentProjektAnteil>> gespeichert;

    private final LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();

    @BeforeEach
    void setUp() {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(7L);
        dokument.setTyp(LieferantDokumentTyp.GUTSCHRIFT);
        gd.setId(7L);
        gd.setDokument(dokument);
        betraege("-");
        Projekt projekt = new Projekt();
        projekt.setId(1L);
        lenient().when(geschaeftsdokumentRepository.findById(7L)).thenReturn(Optional.of(gd));
        lenient().when(projektRepository.findById(1L)).thenReturn(Optional.of(projekt));
        lenient().when(projektAnteilRepository.findByDokumentId(7L)).thenReturn(List.of());
    }

    private void betraege(String vorzeichen) {
        gd.setBetragNetto(new BigDecimal(vorzeichen + "100.00"));
        gd.setBetragBrutto(new BigDecimal(vorzeichen + "119.00"));
    }

    private void positionen(String... summen) {
        List<LieferantDokumentPosition> liste = Arrays.stream(summen).map(s -> {
            LieferantDokumentPosition p = new LieferantDokumentPosition();
            p.setId((long) Arrays.asList(summen).indexOf(s) + 1);
            p.setGeschaeftsdokument(gd);
            p.setPositionsArt(PositionsArt.WARE);
            p.setBezeichnung("Flachstahl");
            p.setMenge(new BigDecimal("-2"));
            p.setEinzelpreis(new BigDecimal("50"));
            p.setGesamtpreisNetto(new BigDecimal(s));
            return p;
        }).toList();
        lenient().when(positionRepository.findByGeschaeftsdokumentId(7L)).thenReturn(liste);
    }

    private BigDecimal gespeicherterBetrag() {
        verify(projektAnteilRepository).saveAll(gespeichert.capture());
        return gespeichert.getValue().getFirst().getBerechneterBetrag();
    }

    private static LieferantDokumentZuordnungService.Anteil anteil(String betrag, String prozent) {
        return new LieferantDokumentZuordnungService.Anteil(1L, null, betrag == null ? null : new BigDecimal(betrag),
                prozent == null ? null : new BigDecimal(prozent), null, null);
    }

    @ParameterizedTest
    @ValueSource(strings = { "-", "" })
    void positiverBetragWirdAlsMinderungGespeichert(String vorzeichen) {
        betraege(vorzeichen);

        service.speichereAnteile(7L, List.of(anteil("119.00", null)), null);

        assertThat(gespeicherterBetrag()).isEqualByComparingTo("-119");
    }

    @ParameterizedTest
    @ValueSource(strings = { "-", "" })
    void prozentAuchBeiAlterPositiverGutschrift(String vorzeichen) {
        betraege(vorzeichen);

        service.speichereAnteile(7L, List.of(anteil(null, "50")), null);

        assertThat(gespeicherterBetrag()).isEqualByComparingTo("-59.50");
    }

    @ParameterizedTest
    @ValueSource(strings = { "-10", "0", "119.01" })
    void negativNullOderZuHochWirdAbgelehnt(String betrag) {
        assertThatThrownBy(() -> service.speichereAnteile(7L, List.of(anteil(betrag, null)), null))
                .isInstanceOf(IllegalArgumentException.class);
        verify(projektAnteilRepository, never()).saveAll(any());
    }

    @Test
    void uebersichtUndVorschauZeigenAllesPositiv() {
        positionen("-100.00");

        var uebersicht = service.positionsUebersicht(7L);
        assertThat(uebersicht.betragNetto()).isEqualByComparingTo("100");
        assertThat(uebersicht.betragBrutto()).isEqualByComparingTo("119");
        assertThat(uebersicht.summePositionen()).isEqualByComparingTo("100");
        assertThat(uebersicht.abweichung()).isEqualByComparingTo("0");
        assertThat(uebersicht.positionen().getFirst().gesamtpreisNetto()).isEqualByComparingTo("100");
        assertThat(uebersicht.positionen().getFirst().menge()).isEqualByComparingTo("2");

        var vorschau = service.vorschau(7L, List.of(new PositionsZiel(1L, 1L, null, null)));
        assertThat(vorschau.speicherbar()).isTrue();
        assertThat(vorschau.ziele().getFirst().betrag()).isEqualByComparingTo("119");
        assertThat(vorschau.warenwert()).isEqualByComparingTo("100");
    }

    /** Beleg negativ, Zeilen positiv ausgelesen (oder umgekehrt): beides ergibt dieselbe Minderung. */
    @ParameterizedTest
    @ValueSource(strings = { "100.00", "-100.00" })
    void nachPositionenGespeichert(String summe) {
        positionen(summe);

        service.speichereNachPositionen(7L, new DokumentPositionenDto.AufteilungRequest(
                List.of(new PositionsZiel(1L, 1L, null, null)), List.of()), null);

        assertThat(gespeicherterBetrag()).isEqualByComparingTo("-119");
    }

    /** Eine Gegenbuchung innerhalb der Gutschrift behält ihr eigenes Vorzeichen. */
    @Test
    void gegenbuchungBleibtNegativ() {
        positionen("-130.00", "30.00");

        assertThat(service.positionsUebersicht(7L).positionen()).extracting(p -> p.gesamtpreisNetto().intValue())
                .containsExactly(130, -30);
    }
}
