package org.example.kalkulationsprogramm.dto.Organigramm;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Eine Karte auf dem Blatt. {@code titel} und {@code rolle} überschreiben die Stammdaten nur im Organigramm.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrganigrammKarte(String id, Art art, Long mitarbeiterId, Long abteilungId, Long positionId, String titel,
        String rolle, Double x, Double y, Double breite, Double hoehe, Boolean gesperrt, Stil stil) {

    public enum Art { MITARBEITER, ABTEILUNG, POSITION, FREI }

    /** Aussehen der Karte, wählt nur der Nutzer. Verbindungen ändern es nie. */
    public enum Stil { KRAEFTIG, HELL, SCHLICHT }
}
