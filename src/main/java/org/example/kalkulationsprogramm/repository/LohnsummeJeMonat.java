package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;

/**
 * Eine Zeile aus {@link LohnabrechnungRepository#summeBruttoJeMonatUndSvGruppe}: Summe Brutto aller
 * Lohnabrechnungen eines Monats, deren Mitarbeiter dieselbe Beschäftigungsart und denselben
 * Zusatzbeitrag der Krankenkasse haben – genau das, wovon der Arbeitgeberanteil abhängt.
 *
 * @param kkZusatzbeitragProzent Zusatzbeitrag der Krankenkasse ({@code null} = keine Krankenkasse)
 */
public record LohnsummeJeMonat(Integer monat, Beschaeftigungsart beschaeftigungsart,
        BigDecimal kkZusatzbeitragProzent, BigDecimal bruttoSumme) {
}
