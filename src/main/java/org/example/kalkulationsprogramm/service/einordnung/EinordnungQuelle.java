package org.example.kalkulationsprogramm.service.einordnung;

/**
 * Wer die Einordnung entschieden hat. Die Automatik überschreibt {@link #HAND} und {@link #SCHUTZ}
 * nie.
 */
public enum EinordnungQuelle {
    /** Erkennung beim Import (oder im Nachlauf). */
    AUTOMATISCH,
    /** Ein Knopf im E-Mail-Center oder die Absender-Sperre. */
    HAND,
    /** Zuordnung von Hand oder unsere Antwort: diese Mail ist sicher echt. */
    SCHUTZ
}
