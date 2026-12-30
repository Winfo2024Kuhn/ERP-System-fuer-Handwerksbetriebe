package org.example.kalkulationsprogramm.dto.Organigramm;

import java.util.List;

/**
 * Was der Nutzer im Editor vor sich hatte: die IDs aus den zuletzt geladenen {@code /bausteine}. Nur das gilt nach dem
 * Speichern als gesehen ({@code docs/organigramm-api.md}, „Glocke“). Fehlt eine Liste, wird dafür nichts Neues bestätigt.
 */
public record OrganigrammBekannt(List<Long> mitarbeiterIds, List<Long> abteilungIds) {

    /** Der Aufrufer hat nicht gesagt, was er gesehen hat. */
    public static final OrganigrammBekannt KEINE_ANGABE = new OrganigrammBekannt(null, null);
}
