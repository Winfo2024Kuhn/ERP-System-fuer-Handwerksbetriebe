package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

import java.math.BigDecimal;
import java.util.List;

/** Stellschrauben des Stundensatz-Rechners für ein Jahr. Prüfung im Service (Meldungen laut Vertrag). */
public record StundensatzEinstellungenRequest(Integer interneQuoteProzent, BigDecimal gewinnProzent,
                                              BigDecimal wagnisProzent, List<AbteilungAufschlag> abteilungAufschlaege) {

    public record AbteilungAufschlag(Long abteilungId, BigDecimal aufschlagEuro) {
    }
}
