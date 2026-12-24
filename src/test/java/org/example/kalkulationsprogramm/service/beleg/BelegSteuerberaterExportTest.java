package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegPositionRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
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
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class BelegSteuerberaterExportTest {

    @Mock private BelegRepository belegRepository;
    @Mock private BelegPositionRepository belegPositionRepository;

    @InjectMocks private BelegSteuerberaterExport export;

    @Test
    @DisplayName("Nur Kassen-Bewegungen; Bank, Kreditkarte, sonstige und Belege ohne Art fehlen")
    void filtertNichtKassenBewegungen() {
        LocalDate von = LocalDate.of(2026, 5, 1);
        LocalDate bis = LocalDate.of(2026, 5, 31);
        given(belegRepository.findValidierteImZeitraumFuerExport(von, bis)).willReturn(List.of(
                beleg(1L, BelegKategorie.KASSE_EINNAHME, 2, "100.00"),
                beleg(2L, BelegKategorie.KASSE_AUSGABE, 5, "25.00"),
                beleg(3L, BelegKategorie.PRIVATENTNAHME, 7, "50.00"),
                beleg(4L, BelegKategorie.PRIVATEINLAGE, 10, "200.00"),
                beleg(5L, BelegKategorie.BANK, 12, "500.00"),
                beleg(6L, BelegKategorie.KREDITKARTE, 15, "80.00"),
                beleg(7L, BelegKategorie.SONSTIGER_BELEG, 18, "30.00"),
                beleg(8L, null, 20, "10.00")));

        List<BelegDto.SteuerberaterExportEntry> result = export.eintraege(von, bis);

        assertThat(result).extracting(BelegDto.SteuerberaterExportEntry::getBelegId).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    @DisplayName("Festgeschriebener Altbeleg mit 0,19 steht mit 19 Prozent in der Liste")
    void altsatzInProzent() {
        LocalDate tag = LocalDate.of(2026, 5, 1);
        Beleg alt = beleg(1L, BelegKategorie.KASSE_AUSGABE, 2, "11.90");
        alt.setMwstSatz(new BigDecimal("0.19"));
        given(belegRepository.findValidierteImZeitraumFuerExport(tag, tag)).willReturn(List.of(alt));

        assertThat(export.eintraege(tag, tag).get(0).getMwstSatz()).isEqualByComparingTo("19");
    }

    private static Beleg beleg(Long id, BelegKategorie kategorie, int tag, String brutto) {
        return geprueft(id, kategorie, LocalDate.of(2026, 5, tag), new BigDecimal(brutto));
    }
}
