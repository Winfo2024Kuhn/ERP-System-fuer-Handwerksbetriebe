package org.example.kalkulationsprogramm.dto.Projekt;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrtHeatmapDto {
    private String ort;
    private String plz;
    private long projekte;
    /** Nettoumsatz der gestellten Rechnungen der Projekte an diesem Ort. */
    private double umsatz;
    private double anteil;
}
