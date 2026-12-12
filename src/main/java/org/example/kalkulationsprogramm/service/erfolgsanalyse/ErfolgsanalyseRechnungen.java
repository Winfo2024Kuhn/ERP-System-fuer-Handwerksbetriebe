package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.LocalDate;
import java.util.List;

import org.example.kalkulationsprogramm.service.rechnung.GestellteRechnungen;
import org.springframework.stereotype.Component;

/**
 * Lädt die Rechnungen, aus denen die Erfolgsanalyse den Umsatz rechnet: alle gestellten Rechnungen eines
 * Jahres nach Rechnungsdatum ({@link GestellteRechnungen}), egal ob bezahlt – dieselbe Menge wie die
 * Rechnungsübersicht. Jede Rechnung zählt genau einmal.
 */
@Component
public class ErfolgsanalyseRechnungen {

    private final GestellteRechnungen gestellteRechnungen;

    public ErfolgsanalyseRechnungen(GestellteRechnungen gestellteRechnungen) {
        this.gestellteRechnungen = gestellteRechnungen;
    }

    /** Gestellte Rechnungen vom 1. Januar bis 31. Dezember des Jahres. */
    public List<UmsatzRechnung> imJahr(int jahr) {
        return gestellteRechnungen.imZeitraum(LocalDate.of(jahr, 1, 1), LocalDate.of(jahr, 12, 31)).stream()
                .map(UmsatzRechnung::aus)
                .toList();
    }
}
