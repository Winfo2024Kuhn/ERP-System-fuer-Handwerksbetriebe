package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/** Skonto und Nachlässe eines Monats, netto. */
public record KundenabzugJeMonat(Integer monat, BigDecimal netto) {
}
