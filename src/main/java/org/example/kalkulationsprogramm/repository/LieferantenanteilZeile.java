package org.example.kalkulationsprogramm.repository;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;

/**
 * Ein Lieferantendokument oder ein Beleg ohne eigenes Dokument (Kassenbon, Ersatzbeleg), ganz oder teilweise
 * einem Projekt zugeordnet – nur das, was die
 * Nachkalkulation braucht.
 *
 * @param prozent             Anteil des Projekts, {@code null} bei Aufteilung nach Betrag
 * @param gespeicherterBetrag beim Zuordnen gespeichert (Altdaten brutto)
 * @param betragNetto         Netto des ganzen Dokuments, {@code null} ohne Geschäftsdaten
 * @param typ                 Gutschriften mindern die Kosten
 * @param belegId             nur bei einem Beleg, dann ist {@code dokumentId} leer
 */
public record LieferantenanteilZeile(Long projektId, Long dokumentId, Integer prozent,
        BigDecimal gespeicherterBetrag, BigDecimal betragNetto, LieferantDokumentTyp typ, Long belegId) {

    /** Zeile eines Lieferantendokuments. */
    public LieferantenanteilZeile(Long projektId, Long dokumentId, Integer prozent, BigDecimal gespeicherterBetrag,
            BigDecimal betragNetto, LieferantDokumentTyp typ) {
        this(projektId, dokumentId, prozent, gespeicherterBetrag, betragNetto, typ, null);
    }
}
