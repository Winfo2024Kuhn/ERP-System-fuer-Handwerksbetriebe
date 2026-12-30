package org.example.kalkulationsprogramm.domain;

public enum ReklamationStatus {
    OFFEN,
    IN_BEARBEITUNG,
    ABGESCHLOSSEN,
    STORNIERT;

    /** Der Lieferant ist noch am Zug. */
    public boolean istOffen() {
        return this == OFFEN || this == IN_BEARBEITUNG;
    }
}
