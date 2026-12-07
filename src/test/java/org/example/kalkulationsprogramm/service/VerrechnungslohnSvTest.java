package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Krankenkasse;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SvSatzTyp;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/** Verrechnungslohn: Arbeitgeberanteil der Sozialversicherung je Lohnzeile. */
class VerrechnungslohnSvTest extends VerrechnungslohnTestAufbau {

    // ==================== berechne(): SV-Berechnung ====================

    @Test
    void sozialversicherungswertWirdMitHaelfteDerSvSaetzeBerechnet() {
        Mitarbeiter ma = mitarbeiter(4L, "Anna", "Mustermann");
        ma.setBeschaeftigungsart(Beschaeftigungsart.REGULAER);
        Krankenkasse kk = new Krankenkasse();
        kk.setName("Test-KK");
        kk.setZusatzbeitragProzent(new BigDecimal("1.60"));
        ma.setKrankenkasse(kk);
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(List.of(ma));
        when(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(4L, 2024))
                .thenReturn(new BigDecimal("40000.00"));
        when(lohnabrechnungRepository.countByMitarbeiterIdAndJahr(4L, 2024)).thenReturn(12L);
        // KV 14.6 / PV 3.4 / RV 18.6 / AV 2.6 → AG-Anteil je halbe = 7.30 / 1.70 / 9.30 / 1.30 = 19.6%
        // KK-Zusatz 1.60% / 2 = 0.80 → gesamt 20.4%, plus U1=0.9, U2=0.24, Insolvenz=0.06 (Beispielwerte aus Migrations-Seed)
        sv(SvSatzTyp.KV_GESAMT, "14.60");
        sv(SvSatzTyp.PV_GESAMT, "3.40");
        sv(SvSatzTyp.RV_GESAMT, "18.60");
        sv(SvSatzTyp.AV_GESAMT, "2.60");
        sv(SvSatzTyp.U1_UMLAGE, "0.00");
        sv(SvSatzTyp.U2_UMLAGE, "0.00");
        sv(SvSatzTyp.INSOLVENZGELDUMLAGE, "0.00");

        VerrechnungslohnErgebnisDto dto = service.berechne(2024);

        // 40000 × 0.204 = 8160 (gerundet)
        BigDecimal agSv = dto.getLohnzeilen().get(0).getAgAnteilSv();
        assertThat(agSv).isEqualByComparingTo("8160.00");
    }
}
