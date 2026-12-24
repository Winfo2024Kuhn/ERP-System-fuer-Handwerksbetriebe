package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KassenbuchMonatsabschlussRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.geprueft;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

/** Kassenbuch: Vorzeichen je Art, laufender Bestand, Belege ohne Datum. */
@ExtendWith(MockitoExtension.class)
class BelegKassenbuchTest {

    @Mock private BelegRepository belegRepository;
    @Mock private KassenbuchMonatsabschlussRepository monatsabschlussRepository;

    @InjectMocks private BelegKassenbuch kassenbuch;

    @Test
    @DisplayName("Einnahme positiv, Ausgabe und Privatentnahme negativ")
    void saldoLogik() {
        Beleg einnahme = geprueft(1L, BelegKategorie.KASSE_EINNAHME, LocalDate.of(2026, 1, 5), new BigDecimal("100.00"));
        Beleg ausgabe = geprueft(2L, BelegKategorie.KASSE_AUSGABE, LocalDate.of(2026, 1, 6), new BigDecimal("30.00"));
        Beleg privat = geprueft(3L, BelegKategorie.PRIVATENTNAHME, LocalDate.of(2026, 1, 7), new BigDecimal("50.00"));
        given(belegRepository.findValidierteByKategorien(eq(BelegStatus.VALIDIERT), anyList()))
                .willReturn(List.of(einnahme, ausgabe, privat));

        BelegDto.KassenbuchResponse r = kassenbuch.kassenbuch(null, null);

        assertThat(r.getSummeEinnahmen()).isEqualByComparingTo("100.00");
        assertThat(r.getSummeAusgaben()).isEqualByComparingTo("30.00");
        assertThat(r.getSummePrivatentnahmen()).isEqualByComparingTo("50.00");
        assertThat(r.getSaldoEnde()).isEqualByComparingTo("20.00"); // +100 - 30 - 50
        assertThat(r.getBewegungen()).hasSize(3);
        assertThat(r.getBewegungen().get(2).getSaldoNachher()).isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("Belege ohne Datum werden ignoriert")
    void ohneDatum() {
        Beleg ohneDatum = geprueft(1L, BelegKategorie.KASSE_EINNAHME, null, new BigDecimal("999.00"));
        Beleg mitDatum = geprueft(2L, BelegKategorie.KASSE_EINNAHME, LocalDate.of(2026, 1, 5), new BigDecimal("100.00"));
        given(belegRepository.findValidierteByKategorien(any(), anyList())).willReturn(List.of(ohneDatum, mitDatum));

        BelegDto.KassenbuchResponse r = kassenbuch.kassenbuch(null, null);

        assertThat(r.getBewegungen()).hasSize(1);
        assertThat(r.getSaldoEnde()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("Leerer Zeitraum: Bestand 0")
    void leer() {
        given(belegRepository.findValidierteByKategorien(any(), anyList())).willReturn(List.of());

        BelegDto.KassenbuchResponse r = kassenbuch.kassenbuch(null, null);

        assertThat(r.getSaldoEnde()).isEqualByComparingTo("0.00");
        assertThat(r.getBewegungen()).isEmpty();
    }

    @Test
    @DisplayName("Festgeschriebener Altbeleg mit 0,19 steht mit 19 Prozent im Kassenbuch")
    void altsatzInProzent() {
        Beleg alt = geprueft(1L, BelegKategorie.KASSE_AUSGABE, LocalDate.of(2026, 1, 5), new BigDecimal("11.90"));
        alt.setMwstSatz(new BigDecimal("0.19"));
        given(belegRepository.findValidierteByKategorien(any(), anyList())).willReturn(List.of(alt));

        assertThat(kassenbuch.kassenbuch(null, null).getBewegungen().get(0).getMwstSatz()).isEqualByComparingTo("19");
    }
}
