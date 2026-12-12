package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.List;

import org.example.kalkulationsprogramm.domain.Materialkosten;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;

/**
 * Kalkulatorische Kennzahlen eines Projekts für die Erfolgsanalyse (rein, ohne Spring):
 * Ergebnis wie in der Nachkalkulation und die Oberkategorie.
 */
final class ProjektNachkalkulation {

    /** Brutto = Netto × 1,19: der Auftragspreis steht brutto am Projekt. */
    private static final double REGEL_STEUERFAKTOR = 1.19;

    private ProjektNachkalkulation() {
    }

    /**
     * Auftragspreis netto (brutto ÷ 1,19) minus Stunden × Arbeitsgang-Stundensatz minus Material.
     * Kalkulatorisch, kein abgeflossenes Geld.
     */
    static double gewinn(Projekt projekt) {
        double netto = projekt.getBruttoPreis() == null ? 0d
                : projekt.getBruttoPreis().doubleValue() / REGEL_STEUERFAKTOR;
        return netto - arbeitskosten(projekt.getZeitbuchungen()) - materialkosten(projekt.getMaterialkosten());
    }

    private static double arbeitskosten(List<Zeitbuchung> zeiten) {
        if (zeiten == null) {
            return 0d;
        }
        double summe = 0d;
        for (Zeitbuchung zeit : zeiten) {
            if (zeit.getAnzahlInStunden() != null && zeit.getArbeitsgangStundensatz() != null
                    && zeit.getArbeitsgangStundensatz().getSatz() != null) {
                summe += zeit.getAnzahlInStunden().doubleValue()
                        * zeit.getArbeitsgangStundensatz().getSatz().doubleValue();
            }
        }
        return summe;
    }

    private static double materialkosten(List<Materialkosten> material) {
        if (material == null) {
            return 0d;
        }
        return material.stream()
                .filter(m -> m.getBetrag() != null)
                .mapToDouble(m -> m.getBetrag().doubleValue())
                .sum();
    }

    /** Oberste Kategorie über der ersten Kategorie des Projekts, ohne Kategorie {@code null}. */
    static Produktkategorie hauptkategorie(Projekt projekt) {
        List<ProjektProduktkategorie> zuordnungen = projekt.getProjektProduktkategorien();
        if (zuordnungen == null || zuordnungen.isEmpty() || zuordnungen.get(0) == null) {
            return null;
        }
        return oberkategorie(zuordnungen.get(0).getProduktkategorie());
    }

    /** Geht von einer Kategorie zur obersten Kategorie hoch. */
    static Produktkategorie oberkategorie(Produktkategorie kategorie) {
        Produktkategorie aktuell = kategorie;
        while (aktuell != null && aktuell.getUebergeordneteKategorie() != null) {
            aktuell = aktuell.getUebergeordneteKategorie();
        }
        return aktuell;
    }
}
