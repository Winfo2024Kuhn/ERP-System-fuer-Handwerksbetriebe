package org.example.kalkulationsprogramm.dto.Projekt;

import lombok.Getter;
import lombok.Setter;
import org.example.kalkulationsprogramm.dto.erfolgsanalyse.BwaAbgleichDto;
import org.example.kalkulationsprogramm.dto.erfolgsanalyse.OffeneKundenrechnungenDto;

import java.util.List;

@Getter
@Setter
public class UmsatzStatistikDto {
    private List<KategorieUmsatzVergleichDto> kategorien;
    private List<MonatsumsatzDto> monatsUmsaetze;
    private ConversionRateDto konversion;
    private List<OrtHeatmapDto> ortHeatmap;
    private List<KategoriePerformanceDto> kategoriePerformance;
    private List<TopKundeDto> topKunden;
    /**
     * Fehlende Lohnabrechnungen je Mitarbeiter und Monat, sortiert nach Monat, dann Name.
     * {@code null} ohne Lohnrecht (nur Admin und Geschäftsführung).
     */
    private List<FehlendeLohnabrechnungDto> fehlendeLohnabrechnungen;
    /**
     * {@code true}, wenn das angefragte Jahr vorbei ist und keine einzige Lohnabrechnung mit Bruttolohn
     * hat (dann ist {@link #fehlendeLohnabrechnungen} leer). {@code null} ohne Lohnrecht.
     */
    private Boolean keineLohnabrechnungenImJahr;
    /** Derzeit nicht bezahlte Kundenrechnungen (unabhängig vom Jahr); {@code null} ohne Finanzen-Recht. */
    private OffeneKundenrechnungenDto offeneKundenrechnungen;
    /**
     * „Ergebnis vor Steuern“ aus der neuesten BWA-Auswertung des Jahres mit gelesenem Ergebnis;
     * {@code null}, wenn es keine gibt oder ohne Finanzen-Recht.
     */
    private BwaAbgleichDto bwaAbgleich;
}
