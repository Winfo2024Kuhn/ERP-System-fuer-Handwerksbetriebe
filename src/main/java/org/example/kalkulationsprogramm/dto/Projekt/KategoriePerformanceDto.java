package org.example.kalkulationsprogramm.dto.Projekt;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class KategoriePerformanceDto {
    private String kategorieName;
    /** Nettoumsatz der gestellten Rechnungen der Projekte dieser Kategorie. */
    private double umsatz;
    private double gewinn; // Total profit
    private long stueckzahl; // Anzahl der Projekte in dieser Kategorie
    private double umsatzVorjahr;
    private double gewinnVorjahr;
    private long stueckzahlVorjahr;
}
