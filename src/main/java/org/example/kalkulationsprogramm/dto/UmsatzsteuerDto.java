package org.example.kalkulationsprogramm.dto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Steuerart;

/**
 * Umsatzsteuer nach der Firmeneinstellung.
 *
 * @param satz    Anteil, z. B. {@code 0.19}; beim Kleinunternehmer 0
 * @param hinweis Pflichthinweis unter der Summe; {@code null} bei Regelbesteuerung
 */
public record UmsatzsteuerDto(Steuerart steuerart, BigDecimal satz, String hinweis) {

    public static UmsatzsteuerDto aus(Steuerart steuerart) {
        return new UmsatzsteuerDto(steuerart, steuerart.getSatz(), steuerart.getHinweis());
    }
}
