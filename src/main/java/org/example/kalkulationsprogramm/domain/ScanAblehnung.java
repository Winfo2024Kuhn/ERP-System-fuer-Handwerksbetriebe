package org.example.kalkulationsprogramm.domain;

/** Der Beleg wurde nicht angenommen, weil der Mitarbeiter diese Dokumentart nicht scannen darf. */
public enum ScanAblehnung {
    /** Der Mitarbeiter hat die Meldung noch nicht weggetippt. */
    OFFEN,
    /** Meldung weggetippt; der Scan steht nicht mehr in seiner Liste. */
    GESEHEN
}
