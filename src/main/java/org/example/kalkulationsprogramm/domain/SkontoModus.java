package org.example.kalkulationsprogramm.domain;

/** Wer im Betrieb über das Skonto auf Kundenrechnungen entscheidet (System-Einstellung, nur Admins). */
public enum SkontoModus {
    /** Kein Skonto: weder am Kunden noch neu auf einem Dokument; Zugesagtes läuft weiter. Auslieferungszustand. */
    AUS,
    /** Die Vorgabe der Einstellungen gilt für jeden Kunden; am Kunden ist nichts änderbar. */
    FUER_ALLE,
    /** Jeder Kunde entscheidet über {@link KundenSkontoRegel}. */
    JE_KUNDE
}
