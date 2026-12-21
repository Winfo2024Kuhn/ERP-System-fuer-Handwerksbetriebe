package org.example.kalkulationsprogramm.dto.offeneposten;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** {@code POST /api/offene-posten/eingang/bezahlt-sammel}: nach der Sammelüberweisung alle als bezahlt markieren. */
public record SammelBezahltAnfrage(LocalDate bezahltAm, List<Posten> posten) {

    /** Eine Rechnung mit dem überwiesenen Bruttobetrag. */
    public record Posten(Long id, BigDecimal gezahltBrutto) {
    }
}
