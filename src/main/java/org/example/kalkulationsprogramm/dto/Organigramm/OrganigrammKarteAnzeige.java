package org.example.kalkulationsprogramm.dto.Organigramm;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Art;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte.Stil;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Karte mit aufgelösten Namen. Die Felder nach {@code stil} sind reine Antwort und werden beim Speichern ignoriert.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrganigrammKarteAnzeige(String id, Art art, Long mitarbeiterId, Long abteilungId, Long positionId,
        String titel, String rolle, Double x, Double y, Double breite, Double hoehe, Boolean gesperrt, Stil stil,
        String stammName, String stammRolle, String stammAbteilung, boolean offen, boolean stammFehlt) {

    public static final String POSITION_OFFEN = "Position offen";

    public static OrganigrammKarteAnzeige aus(OrganigrammKarte k, String stammName, String stammRolle,
            String stammAbteilung, boolean offen, boolean stammFehlt) {
        return new OrganigrammKarteAnzeige(k.id(), k.art(), k.mitarbeiterId(), k.abteilungId(), k.positionId(),
                k.titel(), k.rolle(), k.x(), k.y(), k.breite(), k.hoehe(), k.gesperrt(), k.stil(), stammName, stammRolle,
                stammAbteilung, offen, stammFehlt);
    }

    /** Die Karte ohne Namen aus den Stammdaten. */
    public OrganigrammKarte alsKarte() {
        return new OrganigrammKarte(id, art, mitarbeiterId, abteilungId, positionId, titel, rolle, x, y, breite, hoehe,
                gesperrt, stil);
    }

    /** Was groß auf der Karte steht. */
    public String anzeigeName() {
        if (offen) {
            return POSITION_OFFEN;
        }
        return titel != null ? titel : stammName;
    }

    /** Was klein darunter steht, {@code null} = nichts. */
    public String anzeigeRolle() {
        return rolle != null ? rolle : stammRolle;
    }
}
