package org.example.kalkulationsprogramm.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContactDto {
    private String id; // composite id e.g. "LIEFERANT_1"
    private String name;
    private String email;
    private String type; // MITARBEITER, KUNDE, LIEFERANT, PROJEKT, ANFRAGE, STEUERBERATER
    private String context; // e.g. Bauvorhaben name; null bei MITARBEITER
    /**
     * Name für das An-/CC-Feld, nur bei Personen-Einträgen ({@code LIEFERANT_PERSON_…},
     * {@code STEUERBERATER_PERSON_…}): „Vorname Nachname“. Sonst {@code null} – dann gilt {@link #name}.
     */
    private String anzeigename;
}
