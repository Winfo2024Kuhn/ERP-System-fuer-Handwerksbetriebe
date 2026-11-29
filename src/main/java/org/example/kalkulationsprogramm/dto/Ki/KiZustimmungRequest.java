package org.example.kalkulationsprogramm.dto.Ki;

/** Zustimmung zu einer KI-Funktion mit sensiblen Firmendaten; {@code null} ist eine ungültige Eingabe. */
public record KiZustimmungRequest(Boolean zugestimmt) {
}
