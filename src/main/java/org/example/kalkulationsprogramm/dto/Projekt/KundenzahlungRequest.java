package org.example.kalkulationsprogramm.dto.Projekt;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/**
 * Zahlung eines Kunden erfassen, ändern oder zurücknehmen.
 *
 * @param bezahlt       {@code false} = wieder offen, die übrigen Felder zählen dann nicht
 * @param bezahltAm     Tag des Geldeingangs
 * @param gezahltBrutto eingegangener Betrag
 * @param restErlassen  der Betrieb verlangt den Rest nicht mehr; nötig, wenn ihn kein Skonto deckt
 */
public record KundenzahlungRequest(
        @NotNull(message = "Bitte auswählen, ob die Rechnung bezahlt ist.") Boolean bezahlt,
        LocalDate bezahltAm, BigDecimal gezahltBrutto, boolean restErlassen) {
}
