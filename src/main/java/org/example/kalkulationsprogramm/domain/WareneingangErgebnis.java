package org.example.kalkulationsprogramm.domain;

/** Ergebnis einer Wareneingangskontrolle. */
public enum WareneingangErgebnis {
    PASST,
    /** Mindestens ein Mangel; dazu gehört eine Reklamation. */
    MANGEL
}
