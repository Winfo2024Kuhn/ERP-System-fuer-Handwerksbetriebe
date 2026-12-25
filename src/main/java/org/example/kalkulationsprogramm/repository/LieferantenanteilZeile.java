package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

/**
 * Ein Lieferantendokument, das ganz oder teilweise einem Projekt zugeordnet ist – nur das, was die
 * Nachkalkulation braucht.
 *
 * @param prozent             Anteil des Projekts, {@code null} bei Aufteilung nach Betrag
 * @param gespeicherterBetrag beim Zuordnen gespeichert (Altdaten brutto)
 * @param betragNetto         Netto des ganzen Dokuments, {@code null} ohne Geschäftsdaten
 */
public record LieferantenanteilZeile(Long projektId, Long dokumentId, Integer prozent,
        BigDecimal gespeicherterBetrag, BigDecimal betragNetto) {
}
