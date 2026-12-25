package org.example.kalkulationsprogramm.dto.Bestellung;

import java.math.BigDecimal;

/** Ein Anteil beim Zuordnen: Projekt oder Kostenstelle, dazu Prozent oder Betrag. */
public class ProjektAnteil {
    public Long projektId;
    public Long kostenstelleId; // Optional
    public BigDecimal betrag;
    public BigDecimal prozentanteil;
    public String beschreibung;
    /**
     * Über wie viele Jahre die Kosten verteilt werden sollen (nur Kostenstellen).
     * Null oder 1 = keine Streckung. Beispiel: Zertifizierung alle 3 Jahre = 3.
     */
    public Integer streckungJahre;
}
