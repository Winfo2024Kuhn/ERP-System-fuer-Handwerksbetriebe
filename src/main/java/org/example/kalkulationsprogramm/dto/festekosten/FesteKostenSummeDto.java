package org.example.kalkulationsprogramm.dto.festekosten;

import java.math.BigDecimal;

/** Summe der Monatsbeträge aller festen Kosten, die im aktuellen Monat zählen (2 Stellen). */
public record FesteKostenSummeDto(BigDecimal jeMonatAktuell) {
}
