package org.example.kalkulationsprogramm.service.terminkalender;

import org.example.kalkulationsprogramm.domain.SichtBereich;

/**
 * Arten von Kalendereinträgen, deren Sichtbarkeit der Admin unter Einstellungen → Kalender festlegt
 * (Wert {@code art} der API). Die Reihenfolge ist die Reihenfolge auf der Einstellungsseite. Gespeichert wird
 * über den allgemeinen {@link SichtBereich}.
 */
public enum KalenderSichtArt {
    URLAUB(SichtBereich.KALENDER_URLAUB),
    KRANKHEIT(SichtBereich.KALENDER_KRANKHEIT),
    FORTBILDUNG_ZEITAUSGLEICH(SichtBereich.KALENDER_FORTBILDUNG_ZEITAUSGLEICH),
    GEBURTSTAG_MITARBEITER(SichtBereich.KALENDER_GEBURTSTAG_MITARBEITER),
    GEBURTSTAG_KONTAKTE(SichtBereich.KALENDER_GEBURTSTAG_KONTAKTE);

    private final SichtBereich bereich;

    KalenderSichtArt(SichtBereich bereich) {
        this.bereich = bereich;
    }

    public SichtBereich bereich() {
        return bereich;
    }
}
