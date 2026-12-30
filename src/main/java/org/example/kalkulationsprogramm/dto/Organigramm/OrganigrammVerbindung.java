package org.example.kalkulationsprogramm.dto.Organigramm;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Linie zwischen zwei Karten; {@code von} ist die übergeordnete. {@code punkte} ist der fertige Linienzug. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrganigrammVerbindung(String id, String von, String nach, Seite vonSeite, Seite nachSeite, Linie linie,
        List<Punkt> punkte) {

    public enum Seite { OBEN, RECHTS, UNTEN, LINKS }

    public enum Linie { DURCHGEZOGEN, GESTRICHELT }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Punkt(Double x, Double y) {
    }
}
