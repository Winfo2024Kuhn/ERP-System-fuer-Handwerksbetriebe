package org.example.kalkulationsprogramm.dto.Mitarbeiter;

import java.util.List;

/**
 * Eine Seite der Mitarbeiter-Übersicht ({@code GET /api/mitarbeiter/seite}).
 *
 * @param eintraege     Mitarbeiter dieser Seite (Lohnfelder für Nicht-Admins geleert)
 * @param gesamt        Anzahl aller Treffer über alle Seiten
 * @param seite         tatsächlich gelieferte Seite (ab 0)
 * @param seitenGroesse tatsächlich genutzte Seitengröße (nach den Grenzen des Servers)
 */
public record MitarbeiterSeiteDto(List<MitarbeiterDto> eintraege, long gesamt, int seite, int seitenGroesse) {

    public MitarbeiterSeiteDto {
        eintraege = eintraege == null ? List.of() : List.copyOf(eintraege);
    }
}
