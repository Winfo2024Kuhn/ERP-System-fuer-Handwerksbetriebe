package org.example.kalkulationsprogramm.service.kasse;

import lombok.Getter;

import java.math.BigDecimal;

/** Das Geld in der Kasse reicht nicht, und niemand hat gesagt, woher der Rest kommt. */
@Getter
public class KassengeldFehltException extends RuntimeException {

    private final transient BigDecimal fehlbetrag;

    public KassengeldFehltException(BigDecimal fehlbetrag) {
        super("In der Kasse ist zu wenig Geld. Wähl aus, woher der fehlende Betrag kommt.");
        this.fehlbetrag = fehlbetrag;
    }
}
