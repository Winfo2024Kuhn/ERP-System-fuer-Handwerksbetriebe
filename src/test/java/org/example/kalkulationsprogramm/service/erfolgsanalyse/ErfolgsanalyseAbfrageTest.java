package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.BwaDokumentArt;
import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.Projekt.MonatsumsatzDto;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.dto.erfolgsanalyse.BwaAbgleichDto;
import org.example.kalkulationsprogramm.dto.erfolgsanalyse.OffeneKundenrechnungenDto;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenJeMonat;
import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

class ErfolgsanalyseAbfrageTest {

    private final DateiSpeicherService dateiSpeicher = mock(DateiSpeicherService.class);
    private final LohnZugriff lohnZugriff = mock(LohnZugriff.class);
    private final FinanzenSichtbarkeitService finanzen = mock(FinanzenSichtbarkeitService.class);
    private final FesteKostenJeMonat festeKosten = mock(FesteKostenJeMonat.class);
    private final ProjektDokumentRepository dokumente = mock(ProjektDokumentRepository.class);
    private final BwaUploadRepository bwas = mock(BwaUploadRepository.class);
    private final ErfolgsanalyseAbfrage abfrage = new ErfolgsanalyseAbfrage(dateiSpeicher, lohnZugriff, finanzen,
            festeKosten, dokumente, bwas);
    private final Authentication max = UsernamePasswordAuthenticationToken.authenticated("max", null, List.of());

    private static UmsatzStatistikDto statistik(int... monate) {
        UmsatzStatistikDto dto = new UmsatzStatistikDto();
        dto.setMonatsUmsaetze(java.util.Arrays.stream(monate).mapToObj(m -> {
            MonatsumsatzDto monat = new MonatsumsatzDto();
            monat.setMonat(m);
            return monat;
        }).toList());
        return dto;
    }

    private static Map<Integer, BigDecimal> summen(String betrag) {
        Map<Integer, BigDecimal> m = new LinkedHashMap<>();
        for (int i = 1; i <= 12; i++) {
            m.put(i, new BigDecimal(betrag));
        }
        return m;
    }

    @Test
    void lohnrechtEntscheidetUeberLohnkosten() {
        when(lohnZugriff.darfLohnSehen(max)).thenReturn(true);
        when(dateiSpeicher.holeUmsatzStatistiken(2026, null, true)).thenReturn(statistik(1));

        abfrage.statistiken(2026, null, max);

        verify(dateiSpeicher).holeUmsatzStatistiken(2026, null, true);
    }

    @Test
    void ohneLohnrechtUndOhneAnmeldungKeineLohnkosten() {
        when(dateiSpeicher.holeUmsatzStatistiken(2026, 4, false)).thenReturn(statistik(4));

        abfrage.statistiken(2026, 4, null);

        verify(dateiSpeicher).holeUmsatzStatistiken(2026, 4, false);
    }

    @Test
    void mitFinanzenRechtFesteKostenOffeneRechnungenUndBwaAbgleich() {
        when(finanzen.darfFinanzenSehen(max)).thenReturn(true);
        when(dateiSpeicher.holeUmsatzStatistiken(2026, null, false)).thenReturn(statistik(3, 12));
        when(festeKosten.jeMonat(2026)).thenReturn(summen("3336.36"));
        when(festeKosten.jeMonat(2025)).thenReturn(summen("3000.00"));
        when(dokumente.offeneKundenrechnungen()).thenReturn(new OffeneKundenrechnungenDto(4, new BigDecimal("12500.00")));
        BwaUpload nov = new BwaUpload();
        nov.setJahr(2026);
        nov.setMonat(11);
        nov.setDokumentArt(BwaDokumentArt.AUSWERTUNG);
        nov.setErgebnisVorSteuernKumuliert(new BigDecimal("91463.19"));
        when(bwas.findNeuesteAuswertungMitErgebnis(eq(2026), any())).thenReturn(List.of(nov));

        UmsatzStatistikDto dto = abfrage.statistiken(2026, null, max);

        assertThat(dto.getMonatsUmsaetze().getFirst().getFesteKosten()).isEqualTo(3336.36);
        assertThat(dto.getMonatsUmsaetze().get(1).getFesteKostenVorjahr()).isEqualTo(3000.00);
        assertThat(dto.getOffeneKundenrechnungen()).isEqualTo(new OffeneKundenrechnungenDto(4, new BigDecimal("12500.00")));
        assertThat(dto.getBwaAbgleich()).isEqualTo(new BwaAbgleichDto(2026, 11, new BigDecimal("91463.19")));
        verify(bwas).findNeuesteAuswertungMitErgebnis(2026, PageRequest.of(0, 1));
    }

    @Test
    void bwaJahreswerteOhneMonatZaehlenAlsDezemberUndOhneAuswertungNull() {
        when(finanzen.darfFinanzenSehen(max)).thenReturn(true);
        when(dateiSpeicher.holeUmsatzStatistiken(2025, null, false)).thenReturn(statistik(1));
        when(festeKosten.jeMonat(any(Integer.class))).thenReturn(summen("0.00"));
        BwaUpload jahr = new BwaUpload();
        jahr.setJahr(2025);
        jahr.setErgebnisVorSteuernKumuliert(new BigDecimal("-500.00"));
        when(bwas.findNeuesteAuswertungMitErgebnis(eq(2025), any())).thenReturn(List.of(jahr));

        assertThat(abfrage.statistiken(2025, null, max).getBwaAbgleich())
                .isEqualTo(new BwaAbgleichDto(2025, 12, new BigDecimal("-500.00")));

        when(bwas.findNeuesteAuswertungMitErgebnis(eq(2025), any())).thenReturn(List.of());
        assertThat(abfrage.statistiken(2025, null, max).getBwaAbgleich()).isNull();
    }

    @Test
    void ohneFinanzenRechtBleibenDieNeuenFelderNull() {
        when(dateiSpeicher.holeUmsatzStatistiken(2026, null, false)).thenReturn(statistik(1));

        UmsatzStatistikDto dto = abfrage.statistiken(2026, null, max);

        assertThat(dto.getMonatsUmsaetze().getFirst().getFesteKosten()).isNull();
        assertThat(dto.getMonatsUmsaetze().getFirst().getFesteKostenVorjahr()).isNull();
        assertThat(dto.getOffeneKundenrechnungen()).isNull();
        assertThat(dto.getBwaAbgleich()).isNull();
        verifyNoInteractions(festeKosten, dokumente, bwas);
    }
}
