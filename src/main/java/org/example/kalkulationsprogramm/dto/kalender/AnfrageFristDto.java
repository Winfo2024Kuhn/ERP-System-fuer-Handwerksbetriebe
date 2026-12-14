package org.example.kalkulationsprogramm.dto.kalender;

/** Antwortfrist für Website-Anfragen in Einstellungen → Kalender. */
public record AnfrageFristDto(Boolean aktiv, Integer vonWerktage, Integer bisWerktage) {
}
