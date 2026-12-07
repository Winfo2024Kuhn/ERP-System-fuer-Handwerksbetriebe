package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/**
 * Die Zahlen eines BG-Beitragsbescheids, die für den Satz zählen ({@link BgBeitragsbescheidRepository#alleWerte}).
 *
 * @param jahr      Beitragsjahr
 * @param beitrag   Beitrag laut Bescheid in Euro
 * @param lohnsumme Lohnsumme laut Bescheid in Euro
 */
public record BgBescheidWerte(int jahr, BigDecimal beitrag, BigDecimal lohnsumme) {
}
