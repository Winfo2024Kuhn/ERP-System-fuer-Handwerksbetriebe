package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.dto.Projekt.ConversionRateDto;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.service.steuer.TestSteuer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Einstieg der Erfolgsanalyse: lädt die gestellten Rechnungen und verteilt sie auf die Rechnungen. */
class ErfolgsanalyseStatistikTest {

    private ErfolgsanalyseRechnungen rechnungen;
    private ErfolgsanalyseMonate monate;
    private KonversionRechnung konversion;
    private ErfolgsanalyseStatistik statistik;

    @BeforeEach
    void setUp() {
        rechnungen = mock(ErfolgsanalyseRechnungen.class);
        monate = mock(ErfolgsanalyseMonate.class);
        konversion = mock(KonversionRechnung.class);
        statistik = new ErfolgsanalyseStatistik(rechnungen, monate, konversion, TestSteuer.nettopreise(Steuerart.REGEL));
    }

    private static UmsatzRechnung rechnung(int jahr, int monat, double netto) {
        Kunde kunde = new Kunde();
        kunde.setId((long) monat);
        kunde.setName("Max Mustermann");
        kunde.setOrt("Würzburg");
        Projekt projekt = new Projekt();
        projekt.setId((long) (jahr * 100 + monat));
        projekt.setKundenId(kunde);
        projekt.setAbgeschlossen(true);
        projekt.setBruttoPreis(BigDecimal.ZERO);
        return new UmsatzRechnung(LocalDate.of(jahr, monat, 10), netto, projekt, kunde);
    }

    @Test
    void monatswerteBekommenAlleRechnungenBeiderJahre() {
        List<UmsatzRechnung> dieses = List.of(rechnung(2026, 2, 1000), rechnung(2026, 3, 500));
        List<UmsatzRechnung> vorjahr = List.of(rechnung(2025, 3, 300));
        when(rechnungen.imJahr(2026)).thenReturn(dieses);
        when(rechnungen.imJahr(2025)).thenReturn(vorjahr);
        ConversionRateDto quote = new ConversionRateDto();
        when(konversion.fuer(2026)).thenReturn(quote);

        UmsatzStatistikDto dto = statistik.berechne(2026, 3, true);

        verify(monate).fuelle(dto, 2026, 3, dieses, vorjahr, true);
        assertThat(dto.getKonversion()).isSameAs(quote);
    }

    @Test
    void mitMonatZaehlenKundenOrteUndKategorienNurDiesenMonat() {
        when(rechnungen.imJahr(2026)).thenReturn(List.of(rechnung(2026, 2, 1000), rechnung(2026, 3, 500)));
        when(rechnungen.imJahr(2025)).thenReturn(List.of(rechnung(2025, 3, 300), rechnung(2025, 4, 50)));

        UmsatzStatistikDto dto = statistik.berechne(2026, 3, false);

        assertThat(dto.getTopKunden()).hasSize(1);
        assertThat(dto.getTopKunden().get(0).getUmsatzNetto()).isEqualTo(500.00, offset(0.001));
        assertThat(dto.getOrtHeatmap()).hasSize(1);
        assertThat(dto.getOrtHeatmap().get(0).getUmsatz()).isEqualTo(500.00, offset(0.001));
        assertThat(dto.getKategoriePerformance()).hasSize(1);
        assertThat(dto.getKategoriePerformance().get(0).getUmsatz()).isEqualTo(500.00, offset(0.001));
        assertThat(dto.getKategoriePerformance().get(0).getUmsatzVorjahr()).isEqualTo(300.00, offset(0.001));
        assertThat(dto.getKategorien()).isEmpty();
    }

    @Test
    void ohneMonatZaehltDasGanzeJahr() {
        when(rechnungen.imJahr(2026)).thenReturn(List.of(rechnung(2026, 2, 1000), rechnung(2026, 3, 500)));
        when(rechnungen.imJahr(2025)).thenReturn(List.of());

        UmsatzStatistikDto dto = statistik.berechne(2026, null, false);

        assertThat(dto.getTopKunden()).extracting(k -> k.getUmsatzNetto()).containsExactly(1000.0, 500.0);
        assertThat(dto.getOrtHeatmap().get(0).getUmsatz()).isEqualTo(1500.00, offset(0.001));
    }
}
