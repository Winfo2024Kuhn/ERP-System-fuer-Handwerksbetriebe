package org.example.kalkulationsprogramm.service.nachkalkulation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.LieferantenanteilZeile;
import org.example.kalkulationsprogramm.service.DokumentBetragsvorzeichen;

/**
 * Mit welchem Betrag zugeordnete Lieferantendokumente im Projekt stehen (rein, ohne Spring) – für die Liste
 * am Projekt und für die Nachkalkulation.
 */
public final class Lieferantenanteile {

    private static final BigDecimal HUNDERT = BigDecimal.valueOf(100);

    private Lieferantenanteile() {
    }

    /**
     * Netto des Dokuments × Prozent, auf den Cent gerundet. Ohne Netto oder ohne Prozent (Aufteilung nach
     * Betrag) der gespeicherte Betrag. Der gespeicherte Betrag zählt sonst nicht, weil er bei alten
     * Zuordnungen brutto ist. Eine Gutschrift mindert die Kosten immer, auch wenn sie positiv gespeichert ist.
     */
    public static BigDecimal betrag(LieferantDokumentTyp typ, BigDecimal netto, Integer prozent,
            BigDecimal gespeichert) {
        BigDecimal betrag = netto == null || prozent == null ? gespeichert
                : netto.multiply(BigDecimal.valueOf(prozent)).divide(HUNDERT, 2, RoundingMode.HALF_UP);
        return typ == LieferantDokumentTyp.GUTSCHRIFT ? DokumentBetragsvorzeichen.alsMinderung(betrag) : betrag;
    }

    /**
     * Summe der Anteile eines Projekts. Steht ein Dokument mehrfach am selben Projekt, zählt die letzte
     * Zuordnung – so zeigt es auch die Liste am Projekt.
     */
    static BigDecimal summe(Collection<LieferantenanteilZeile> anteile) {
        if (anteile == null) {
            return BigDecimal.ZERO;
        }
        Map<Long, BigDecimal> jeDokument = new HashMap<>();
        anteile.forEach(a -> jeDokument.put(a.dokumentId(),
                betrag(a.typ(), a.betragNetto(), a.prozent(), a.gespeicherterBetrag())));
        return jeDokument.values().stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
