package org.example.kalkulationsprogramm.domain;

/** Warum ein Kunde weniger gezahlt hat, als offen war. */
public enum KundenabzugArt {
    /** Durch das Skonto der Rechnung gedeckt und rechtzeitig gezahlt. */
    SKONTO,
    /** Jeder andere Abzug: der Betrieb verlangt den Rest nicht mehr (auch Skonto nach Fristablauf). */
    NACHLASS
}
