package org.example.kalkulationsprogramm.dto.Nummern;

import java.time.LocalDateTime;
import java.util.List;

/** Eine Seite des Änderungsprotokolls, neueste zuerst. */
public record NummernProtokollSeiteDto(List<Eintrag> eintraege, int page, int size, long gesamt) {

    public record Eintrag(Long id, LocalDateTime zeitpunkt, String benutzer, String bereich, String beschreibung) {
    }
}
