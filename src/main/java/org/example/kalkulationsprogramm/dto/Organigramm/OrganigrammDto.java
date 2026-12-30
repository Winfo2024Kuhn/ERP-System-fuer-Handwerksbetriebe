package org.example.kalkulationsprogramm.dto.Organigramm;

import java.time.LocalDateTime;
import java.util.List;

/** Antwort von {@code GET} und {@code PUT /api/organigramm}. Ohne gespeichertes Organigramm ist {@code inhalt} null. */
public record OrganigrammDto(boolean vorhanden, long version, LocalDateTime geaendertAm, String geaendertVon,
        OrganigrammAnzeige inhalt, Firma firma, Aenderungen aenderungen) {

    /** @param farbe immer gesetzt, ohne Firmenfarbe die Standardfarbe der PDFs */
    public record Firma(String name, String farbe, boolean logoVorhanden) {
    }

    /**
     * Was sich seit dem letzten Speichern in den Stammdaten getan hat, nur für Admins gefüllt.
     *
     * @param ausgeschieden wie viele Personen auf dem Blatt seitdem nicht mehr aktiv sind
     * @param entfallen     wie viele Abteilungen auf dem Blatt es seitdem nicht mehr gibt
     */
    public record Aenderungen(List<IdName> neueMitarbeiter, int ausgeschieden, List<IdName> neueAbteilungen,
            int entfallen) {

        public static final Aenderungen KEINE = new Aenderungen(List.of(), 0, List.of(), 0);
    }
}
