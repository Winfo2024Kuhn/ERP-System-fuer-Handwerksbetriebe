package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/** Skonto und Nachlässe eines Projekts, netto. */
public record KundenabzugJeProjekt(Long projektId, BigDecimal netto) {
}
