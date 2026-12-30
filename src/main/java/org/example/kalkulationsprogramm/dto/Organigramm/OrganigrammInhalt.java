package org.example.kalkulationsprogramm.dto.Organigramm;

import java.util.List;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Das Blatt, wie es der Editor schickt und die Datenbank speichert: Personen nur als ID, Maße in Millimetern. Vom
 * Browser kommende Inhalte zuerst durch {@code service.organigramm.OrganigrammPruefung}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrganigrammInhalt(OrganigrammFormat format, OrganigrammAusrichtung ausrichtung, String titel,
        Double schriftPt, List<OrganigrammKarte> karten, List<OrganigrammVerbindung> verbindungen) {
}
