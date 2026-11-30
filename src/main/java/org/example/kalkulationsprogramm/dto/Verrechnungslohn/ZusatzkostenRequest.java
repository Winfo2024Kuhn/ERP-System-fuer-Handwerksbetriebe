package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

import java.math.BigDecimal;

/** Freie Zusatzkosten eines Jahres (z. B. eine privat bezahlte Versicherung). */
public record ZusatzkostenRequest(String bezeichnung, BigDecimal betragJahr) {
}
