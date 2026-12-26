package org.example.kalkulationsprogramm.dto.signatur;

import java.time.LocalDateTime;

/**
 * Firmenstandard für Signaturen. Ohne gespeicherten Standard ({@code vorhanden = false}) ist {@code daten} ein
 * Vorschlag und {@code version} {@code null}.
 */
public record FirmenstandardDto(boolean vorhanden, SignaturDaten daten, boolean handyAusMitarbeiter,
        boolean festnetzAusMitarbeiter, LocalDateTime geaendertAm, String geaendertVon, Long version) {

    /** @param version zuletzt geladener Stand; {@code null} beim ersten Speichern */
    public record Speichern(SignaturDaten daten, boolean handyAusMitarbeiter, boolean festnetzAusMitarbeiter, Long version) {
    }

    /** @param aktualisiert so viele aktive Benutzer haben danach die neue Signatur */
    public record Gespeichert(FirmenstandardDto standard, int aktualisiert) {
    }
}
