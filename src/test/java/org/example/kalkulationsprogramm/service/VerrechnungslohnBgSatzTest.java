package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Gewerk;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** Verrechnungslohn: BG-Satz und seine Herkunft (Bescheid, eigener Satz, Gewerk). */
class VerrechnungslohnBgSatzTest extends VerrechnungslohnTestAufbau {

    // ==================== berechne(): BG-Satz aus Firmeninformation ====================

    @Test
    void bgSatzWirdAusFirmeninformationOverrideGenutzt() {
        Firmeninformation firma = new Firmeninformation();
        Gewerk gewerk = new Gewerk();
        gewerk.setName("Schlosserei");
        gewerk.setBgName("BG-BAU");
        gewerk.setBgSatzProzent(new BigDecimal("2.00"));
        firma.setGewerk(gewerk);
        firma.setBgSatzOverride(new BigDecimal("3.50"));
        when(firmeninformationRepository.findById(1L)).thenReturn(Optional.of(firma));

        Mitarbeiter ma = mitarbeiter(6L, "Lisa", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(6L, 2024))
                .thenReturn(new BigDecimal("10000.00"));
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(6L, 2024)).thenReturn(12L);

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        // 10.000 × 3.5% = 350 (Override schlaegt Gewerk)
        assertThat(dto.getLohnzeilen().get(0).getBgBeitrag()).isEqualByComparingTo("350.00");
        assertThat(dto.getBgSatz().quelle())
                .isEqualTo(org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzQuelle.EIGENER_SATZ);
        assertThat(dto.getBgSatz().prozent()).isEqualByComparingTo("3.50");
    }

    @Test
    void bgSatzKommtAusDemBescheidDesVorjahresVorEigenemSatz() {
        Firmeninformation firma = new Firmeninformation();
        firma.setBgSatzOverride(new BigDecimal("3.50"));
        when(firmeninformationRepository.findById(1L)).thenReturn(Optional.of(firma));
        when(bgBescheidRepository.alleWerte()).thenReturn(List.of(
                new org.example.kalkulationsprogramm.repository.BgBescheidWerte(2023,
                        new BigDecimal("200.00"), new BigDecimal("10000.00"))));

        Mitarbeiter ma = mitarbeiter(6L, "Lisa", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(6L, 2024))
                .thenReturn(new BigDecimal("10000.00"));
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(6L, 2024)).thenReturn(12L);

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        // Bescheid 2023: 200 / 10.000 = 2 % → 10.000 × 2 % = 200
        assertThat(dto.getLohnzeilen().get(0).getBgBeitrag()).isEqualByComparingTo("200.00");
        assertThat(dto.getBgSatz().quelle())
                .isEqualTo(org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzQuelle.BESCHEID);
        assertThat(dto.getBgSatz().bescheidJahr()).isEqualTo(2023);
        assertThat(dto.getBgSatz().prozent()).isEqualByComparingTo("2.0000");
    }
}
