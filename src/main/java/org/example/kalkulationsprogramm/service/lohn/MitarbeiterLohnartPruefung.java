package org.example.kalkulationsprogramm.service.lohn;

import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.MitarbeiterErstellenDto;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

/**
 * Prüft Lohnart, festen Monatslohn und „keine verkaufbaren Stunden“ aus dem Mitarbeiter-Formular
 * und überträgt sie auf den Mitarbeiter. Rein, ohne Spring; {@code MitarbeiterService} ruft sie
 * nach der Beschäftigungsart auf (die Minijob-Grenze hängt davon ab).
 */
public final class MitarbeiterLohnartPruefung {

    /** Obergrenze gegen Tippfehler (Spalte NUMERIC(10,2)). */
    private static final BigDecimal HOECHSTBETRAG = new BigDecimal("99999999.99");

    private MitarbeiterLohnartPruefung() {
    }

    public static void uebernehme(MitarbeiterErstellenDto dto, Mitarbeiter mitarbeiter) {
        Lohnart lohnart = lies(dto.getLohnart());
        BigDecimal fest = null;
        if (lohnart == Lohnart.MONATSLOHN) {
            fest = dto.getFesterMonatslohn();
            if (fest == null || fest.signum() <= 0) {
                throw fehler("Bitte einen festen Monatslohn über 0 € eintragen.");
            }
            if (fest.compareTo(HOECHSTBETRAG) > 0) {
                throw fehler("Der feste Monatslohn ist zu hoch.");
            }
        }
        if (lohnart == Lohnart.MINIJOB_GRENZE && mitarbeiter.getBeschaeftigungsart() != Beschaeftigungsart.MINIJOB) {
            throw fehler("Die Minijob-Grenze geht nur bei Beschäftigungsart Minijob.");
        }
        mitarbeiter.setLohnart(lohnart);
        mitarbeiter.setFesterMonatslohn(fest);
        mitarbeiter.setKeineVerkaufbarenStunden(Boolean.TRUE.equals(dto.getKeineVerkaufbarenStunden()));
    }

    private static Lohnart lies(String wert) {
        if (wert == null || wert.isBlank()) {
            return Lohnart.STUNDENLOHN;
        }
        for (Lohnart art : Lohnart.values()) {
            if (art.name().equals(wert)) {
                return art;
            }
        }
        throw fehler("Bitte eine gültige Lohnart wählen.");
    }

    private static ResponseStatusException fehler(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
