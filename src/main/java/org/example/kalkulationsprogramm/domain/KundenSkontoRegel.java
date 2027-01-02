package org.example.kalkulationsprogramm.domain;

/** Skonto eines Kunden; zählt nur bei {@link SkontoModus#JE_KUNDE}. */
public enum KundenSkontoRegel {
    /** Wie in den Einstellungen. */
    STANDARD,
    /** Eigene Prozent und Tage am Kunden. */
    EIGENES,
    /** Dieser Kunde bekommt keines. */
    KEIN
}
