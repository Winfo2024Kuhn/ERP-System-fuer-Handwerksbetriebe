package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/**
 * Summe Bruttolohn aller Lohnabrechnungen eines Jahres ({@link LohnabrechnungRepository#bruttoSummeJeJahr}).
 */
public record LohnsummeJeJahr(Integer jahr, BigDecimal bruttoSumme) {
}
