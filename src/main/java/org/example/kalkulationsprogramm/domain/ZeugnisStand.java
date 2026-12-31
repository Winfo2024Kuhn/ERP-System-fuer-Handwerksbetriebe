package org.example.kalkulationsprogramm.domain;

/** Wie weit ein Werkstoffzeugnis-Dokument aufgeteilt ist (docs/WERKSTOFFZEUGNISSE.md). */
public enum ZeugnisStand {
    /** Die KI teilt gerade auf. */
    WIRD_GELESEN,
    /** Ein Teil über alle Seiten. */
    GANZ,
    AUFGETEILT,
    /** Aufgeteilt, aber jemand soll nachsehen. */
    PRUEFEN,
    /** Das Aufteilen ist fehlgeschlagen, das Dokument ist ganz geblieben. */
    NICHT_GELESEN
}
