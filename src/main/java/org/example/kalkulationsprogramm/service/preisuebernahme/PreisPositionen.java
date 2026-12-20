package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.util.List;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;

/**
 * Macht aus Belegpositionen die Eingabe der Preisuebernahme ({@link PreisUebernahmeService.Position}).
 * Nur {@link PositionsArt#WARE}: Fracht, Zuschlaege und Rabattzeilen sind kein Einkaufspreis eines
 * Artikels. Rein, ohne Spring.
 */
public final class PreisPositionen {

    private PreisPositionen() {
    }

    /**
     * Positionen frisch aus der Analyse (noch nicht gespeichert); {@code null} = keine. Ohne Art zählt als Ware,
     * weil sie so gespeichert wird ({@code LieferantDokumentPosition.positionsArt} ist standardmäßig WARE).
     */
    public static List<PreisUebernahmeService.Position> ausAnalyse(List<AusgelesenePosition> positionen) {
        if (positionen == null) {
            return List.of();
        }
        return positionen.stream()
                .filter(p -> p.positionsArt() == null || p.positionsArt() == PositionsArt.WARE)
                .map(p -> new PreisUebernahmeService.Position(p.externeArtikelnummer(), p.einzelpreis(),
                        p.preiseinheit(), p.mengeneinheit()))
                .toList();
    }

    /**
     * Gespeicherte Positionen eines Belegs ({@code lieferant_dokument_position}); genau wie die SQL-Abfrage
     * der offenen Nummern nur {@code positions_art = 'WARE'} (die Spalte ist nie leer).
     */
    public static List<PreisUebernahmeService.Position> ausGespeicherten(List<LieferantDokumentPosition> positionen) {
        return positionen.stream()
                .filter(p -> p.getPositionsArt() == PositionsArt.WARE)
                .map(p -> new PreisUebernahmeService.Position(p.getExterneArtikelnummer(), p.getEinzelpreis(),
                        p.getPreiseinheit(), p.getMengeneinheit()))
                .toList();
    }
}
