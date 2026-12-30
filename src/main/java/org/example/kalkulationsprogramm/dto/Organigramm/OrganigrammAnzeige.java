package org.example.kalkulationsprogramm.dto.Organigramm;

import java.util.List;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Das Blatt mit aufgelösten Namen: Antwort an den Editor, Vorlage für das PDF und Inhalt eines Stands. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrganigrammAnzeige(OrganigrammFormat format, OrganigrammAusrichtung ausrichtung, String titel,
        Double schriftPt, List<OrganigrammKarteAnzeige> karten, List<OrganigrammVerbindung> verbindungen) {

    /** Das Blatt ohne Namen aus den Stammdaten, wie es gespeichert wird. */
    public OrganigrammInhalt alsInhalt() {
        return new OrganigrammInhalt(format, ausrichtung, titel, schriftPt,
                karten.stream().map(OrganigrammKarteAnzeige::alsKarte).toList(), verbindungen);
    }
}
