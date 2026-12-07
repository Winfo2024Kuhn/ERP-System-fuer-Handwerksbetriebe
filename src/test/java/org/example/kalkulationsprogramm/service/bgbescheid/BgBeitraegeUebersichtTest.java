package org.example.kalkulationsprogramm.service.bgbescheid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.BgBeitragsbescheid;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Gewerk;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgBeitragsJahrDto;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzQuelle;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidFassungRepository;
import org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository;
import org.example.kalkulationsprogramm.repository.BgBescheidWerte;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.LohnsummeJeJahr;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Übersicht „Unfallversicherung“: Jahre seitenweise, Lohnsumme laut ERP, Hochrechnung, Kalkulationssatz. */
class BgBeitraegeUebersichtTest {

    private static final Clock UHR = Clock.fixed(Instant.parse("2026-12-07T10:00:00Z"), ZoneId.of("Europe/Berlin"));

    @TempDir Path ordner;

    private BgBeitragsbescheidRepository bescheide;
    private LohnabrechnungRepository lohnabrechnungen;
    private BgBeitragsbescheidFassungRepository fassungRepository;
    private BgBeitraegeUebersicht uebersicht;

    @BeforeEach
    void setUp() {
        bescheide = mock(BgBeitragsbescheidRepository.class);
        lohnabrechnungen = mock(LohnabrechnungRepository.class);
        fassungRepository = mock(BgBeitragsbescheidFassungRepository.class);
        FirmeninformationRepository firmen = mock(FirmeninformationRepository.class);
        Gewerk gewerk = new Gewerk();
        gewerk.setName("Metallbau");
        gewerk.setBgSatzProzent(new BigDecimal("1.85"));
        Firmeninformation firma = new Firmeninformation();
        firma.setGewerk(gewerk);
        when(firmen.findById(1L)).thenReturn(Optional.of(firma));
        when(fassungRepository.anzahlJeBescheid(anyList())).thenReturn(List.<Object[]>of(new Object[] { 7L, 2L }));
        uebersicht = new BgBeitraegeUebersicht(bescheide, lohnabrechnungen,
                new BgSatzRegelLader(bescheide, firmen),
                new BgBescheidAnzeige(bescheide, fassungRepository, new BgBescheidDateiablage(ordner.toString())), UHR);
    }

    private static BgBeitragsbescheid bescheid2025() {
        BgBeitragsbescheid b = new BgBeitragsbescheid();
        b.setId(7L);
        b.setJahr(2025);
        b.setBeitrag(new BigDecimal("3786.00"));
        b.setLohnsumme(new BigDecimal("176900.00"));
        b.setPdfOriginalname("BGHM-Bescheid-2025.pdf");
        b.setEingetragenAm(LocalDateTime.of(2026, 4, 12, 9, 30));
        b.setGeaendertAm(LocalDateTime.of(2026, 4, 12, 9, 30));
        return b;
    }

    @Test
    void jahreMitLohnsummeHochrechnungUndBescheid() {
        when(bescheide.alleWerte()).thenReturn(List.of(new BgBescheidWerte(2025,
                new BigDecimal("3786.00"), new BigDecimal("176900.00"))));
        when(bescheide.anzahlJahre(2025, 2026)).thenReturn(4L);
        when(bescheide.jahreSeite(2025, 2026, 10, 0)).thenReturn(List.of(2026, 2025, 2024, 2023));
        when(bescheide.findByJahrIn(anyList())).thenReturn(List.of(bescheid2025()));
        when(lohnabrechnungen.bruttoSummeJeJahr(anyList())).thenReturn(List.of(
                new LohnsummeJeJahr(2026, new BigDecimal("182400.00")),
                new LohnsummeJeJahr(2025, new BigDecimal("176900.00")),
                new LohnsummeJeJahr(2024, new BigDecimal("100000.00"))));

        Seite<BgBeitragsJahrDto> dto = uebersicht.seite(0, 10);

        BgSatzHerkunft satz = uebersicht.kalkulationssatz();
        assertThat(satz.quelle()).isEqualTo(BgSatzQuelle.BESCHEID);
        assertThat(satz.bescheidJahr()).isEqualTo(2025);
        assertThat(satz.prozent()).isEqualByComparingTo("2.1402");
        assertThat(dto.gesamt()).isEqualTo(4);
        assertThat(dto.seite()).isZero();
        assertThat(dto.seitenGroesse()).isEqualTo(10);
        assertThat(dto.eintraege()).extracting(BgBeitragsJahrDto::jahr).containsExactly(2026, 2025, 2024, 2023);

        BgBeitragsJahrDto j2026 = dto.eintraege().get(0);
        assertThat(j2026.lohnsummeErp()).isEqualByComparingTo("182400.00");
        assertThat(j2026.hochgerechnetProzent()).isEqualByComparingTo("2.1402");
        assertThat(j2026.hochgerechnetBeitrag()).isEqualByComparingTo("3903.72");
        assertThat(j2026.bescheid()).isNull();

        BgBeitragsJahrDto j2025 = dto.eintraege().get(1);
        // ohne den eigenen Bescheid gälte für 2025 nur das Gewerk (kein anderer Bescheid)
        assertThat(j2025.hochgerechnetProzent()).isEqualByComparingTo("1.85");
        assertThat(j2025.hochgerechnetBeitrag()).isEqualByComparingTo("3272.65");
        assertThat(j2025.bescheid().id()).isEqualTo(7L);
        assertThat(j2025.bescheid().satzProzent()).isEqualByComparingTo("2.1402");
        assertThat(j2025.bescheid().pdfName()).isEqualTo("BGHM-Bescheid-2025.pdf");
        assertThat(j2025.bescheid().anzahlFassungen()).isEqualTo(2);

        BgBeitragsJahrDto j2023 = dto.eintraege().get(3);
        assertThat(j2023.lohnsummeErp()).isEqualByComparingTo("0.00");
        assertThat(j2023.hochgerechnetProzent()).isEqualByComparingTo("2.1402");
        assertThat(j2023.hochgerechnetBeitrag()).isEqualByComparingTo("0.00");
    }

    @Test
    void ohneAllesKalkulationssatzVomGewerk() {
        when(bescheide.alleWerte()).thenReturn(List.of());
        when(bescheide.anzahlJahre(2025, 2026)).thenReturn(2L);
        when(bescheide.jahreSeite(2025, 2026, 10, 0)).thenReturn(List.of(2026, 2025));
        when(bescheide.findByJahrIn(anyList())).thenReturn(List.of());
        when(lohnabrechnungen.bruttoSummeJeJahr(anyList())).thenReturn(List.of());

        Seite<BgBeitragsJahrDto> dto = uebersicht.seite(0, 10);

        assertThat(uebersicht.kalkulationssatz().quelle()).isEqualTo(BgSatzQuelle.GEWERK);
        assertThat(uebersicht.kalkulationssatz().gewerkName()).isEqualTo("Metallbau");
        assertThat(dto.eintraege()).hasSize(2).allSatisfy(j -> assertThat(j.lohnsummeErp()).isEqualByComparingTo("0"));
    }

    @Test
    void seiteUndGroesseWerdenBegrenzt() {
        when(bescheide.alleWerte()).thenReturn(List.of());
        when(bescheide.anzahlJahre(2025, 2026)).thenReturn(100L);
        when(bescheide.jahreSeite(anyInt(), anyInt(), anyInt(), anyInt())).thenReturn(List.of());
        when(bescheide.findByJahrIn(anyList())).thenReturn(List.of());
        when(lohnabrechnungen.bruttoSummeJeJahr(anyList())).thenReturn(List.of());

        Seite<BgBeitragsJahrDto> riesig = uebersicht.seite(-1, 100_000);
        assertThat(riesig.seite()).isZero();
        assertThat(riesig.seitenGroesse()).isEqualTo(30);
        verify(bescheide).jahreSeite(2025, 2026, 30, 0);

        Seite<BgBeitragsJahrDto> zweite = uebersicht.seite(2, 0);
        assertThat(zweite.seitenGroesse()).isEqualTo(1);
        verify(bescheide).jahreSeite(eq(2025), eq(2026), eq(1), eq(2));
    }

    @Test
    void riesigeSeiteLaeuftNichtUeberStatt500() {
        when(bescheide.alleWerte()).thenReturn(List.of());
        when(bescheide.anzahlJahre(2025, 2026)).thenReturn(4L);

        Seite<BgBeitragsJahrDto> dto = uebersicht.seite(Integer.MAX_VALUE, 30);

        assertThat(dto.eintraege()).isEmpty();
        assertThat(dto.gesamt()).isEqualTo(4);
        assertThat(dto.seite()).isEqualTo(Integer.MAX_VALUE / 30);
        verify(bescheide, never()).jahreSeite(anyInt(), anyInt(), anyInt(), anyInt());
    }

    // ==================== Ein Jahr ====================

    @Test
    void einJahrMitBescheidNurMitAbfragenFuerDiesesJahr() {
        when(bescheide.alleWerte()).thenReturn(List.of(new BgBescheidWerte(2025,
                new BigDecimal("3786.00"), new BigDecimal("176900.00"))));
        when(bescheide.findByJahr(2025)).thenReturn(Optional.of(bescheid2025()));
        when(lohnabrechnungen.bruttoSummeJeJahr(List.of(2025))).thenReturn(List.of(
                new LohnsummeJeJahr(2025, new BigDecimal("176900.00"))));

        BgBeitragsJahrDto dto = uebersicht.jahr(" 2025 ");

        assertThat(dto.jahr()).isEqualTo(2025);
        assertThat(dto.lohnsummeErp()).isEqualByComparingTo("176900.00");
        assertThat(dto.hochgerechnetProzent()).isEqualByComparingTo("1.85");
        assertThat(dto.hochgerechnetBeitrag()).isEqualByComparingTo("3272.65");
        assertThat(dto.bescheid().id()).isEqualTo(7L);
        assertThat(dto.bescheid().anzahlFassungen()).isEqualTo(2);
        verify(bescheide, never()).jahreSeite(anyInt(), anyInt(), anyInt(), anyInt());
        verify(bescheide, never()).findByJahrIn(anyList());
    }

    @Test
    void einJahrOhneLohnUndOhneBescheidGibtTrotzdemEineZeile() {
        when(bescheide.alleWerte()).thenReturn(List.of());
        when(bescheide.findByJahr(2010)).thenReturn(Optional.empty());
        when(lohnabrechnungen.bruttoSummeJeJahr(List.of(2010))).thenReturn(List.of());

        BgBeitragsJahrDto dto = uebersicht.jahr("2010");

        assertThat(dto.jahr()).isEqualTo(2010);
        assertThat(dto.lohnsummeErp()).isEqualByComparingTo("0.00");
        assertThat(dto.hochgerechnetProzent()).isEqualByComparingTo("1.85");
        assertThat(dto.hochgerechnetBeitrag()).isEqualByComparingTo("0.00");
        assertThat(dto.bescheid()).isNull();
    }

    @Test
    void einJahrAusserhalbDesBereichsIstEinEingabefehler() {
        for (String jahr : new String[] { "1999", "2028", "abc", "", null, "'; DROP TABLE x; --" }) {
            assertThatThrownBy(() -> uebersicht.jahr(jahr)).isInstanceOf(UngueltigeEingabeException.class)
                    .hasMessage("Bitte ein Jahr zwischen 2000 und 2027 angeben.");
        }
        assertThat(uebersicht.jahr("2027").jahr()).isEqualTo(2027);
    }
}
