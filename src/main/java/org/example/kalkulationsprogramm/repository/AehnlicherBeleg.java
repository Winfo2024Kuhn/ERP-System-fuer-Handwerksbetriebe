package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Früherer Beleg desselben Lieferanten samt Kontierung, als Vergleich für den KI-Vorschlag. Ein auf mehrere
 * Kostenstellen aufgeteilter Beleg kommt je Kostenstelle einmal.
 */
public record AehnlicherBeleg(Long belegId, LocalDate belegDatum, String beschreibung, BigDecimal betragBrutto,
                              Long kostenstelleId, String kostenstelle, Long sachkontoId, String sachkonto) {
}
