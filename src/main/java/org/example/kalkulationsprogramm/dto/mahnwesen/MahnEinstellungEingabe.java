package org.example.kalkulationsprogramm.dto.mahnwesen;

import java.math.BigDecimal;

/**
 * Anfrage zu {@code PUT /api/firma/mahnverfahren}, Felder wie {@link MahnEinstellungDto}. Die Tage kommen als
 * {@code BigDecimal} an, weil Jackson „7.5“ sonst still auf 7 kürzt.
 */
public record MahnEinstellungEingabe(Boolean aktiv, BigDecimal tageBisZahlungserinnerung,
        BigDecimal fristZahlungserinnerung, BigDecimal fristErsteMahnung, BigDecimal fristZweiteMahnung) {
}
