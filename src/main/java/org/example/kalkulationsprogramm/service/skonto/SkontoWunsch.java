package org.example.kalkulationsprogramm.service.skonto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Skonto;

/**
 * Was eine Anfrage am Skonto eines Dokuments ändern will.
 *
 * @param aktiv                 {@code null} = keine Angabe, {@code false} = abschalten
 * @param abweichungBestaetigt  {@code true} = darf schlechter sein als dem Kunden zugesagt
 */
public record SkontoWunsch(Boolean aktiv, BigDecimal prozent, Integer tage, Boolean abweichungBestaetigt) {

    public static final SkontoWunsch KEINE_ANGABE = new SkontoWunsch(null, null, null, null);

    boolean istAngegeben() {
        return aktiv != null;
    }

    /** Gewünschtes Skonto, noch ungeprüft. */
    Skonto skonto() {
        return Boolean.TRUE.equals(aktiv) ? new Skonto(prozent, tage) : Skonto.KEINES;
    }
}
