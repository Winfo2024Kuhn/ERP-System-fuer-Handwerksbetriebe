package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

import java.math.BigDecimal;

/** @param satz Verkaufspreis je Stunde ohne Abteilungs-Aufschlag */
public record UebernahmeErgebnisDto(int aktualisierteArbeitsgaenge, int jahr, BigDecimal satz) {
}
