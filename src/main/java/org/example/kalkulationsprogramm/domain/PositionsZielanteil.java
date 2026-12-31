package org.example.kalkulationsprogramm.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * So viel einer Position geht an ein Projekt oder eine Kostenstelle.
 *
 * @param menge Teilmenge, immer positiv; bei einem einzigen Ziel die ganze Menge, dann auch {@code null}
 */
public record PositionsZielanteil(Projekt projekt, Kostenstelle kostenstelle, BigDecimal menge) {

    public Long projektId() {
        return projekt == null ? null : projekt.getId();
    }

    public Long kostenstelleId() {
        return kostenstelle == null ? null : kostenstelle.getId();
    }

    public boolean gehoertZuProjekt(Long id) {
        return id != null && Objects.equals(projektId(), id);
    }
}
