package org.example.kalkulationsprogramm.dto.Organigramm;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.OrganigrammAusrichtung;
import org.example.kalkulationsprogramm.domain.OrganigrammFormat;

/** Ein festgehaltener Stand in der Liste, ohne Inhalt. */
public record OrganigrammStandZeile(Long id, Integer nummer, LocalDateTime erstelltAm, String erstelltVon, String notiz,
        Integer anzahlKarten, OrganigrammFormat format, OrganigrammAusrichtung ausrichtung) {
}
