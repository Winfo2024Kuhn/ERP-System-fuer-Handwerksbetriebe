package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.service.steuer.Nettopreise;
import org.example.kalkulationsprogramm.service.steuer.ProjektNettopreise;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rechnet die Zahlen der Erfolgsanalyse aus den gestellten Rechnungen ({@link ErfolgsanalyseRechnungen}):
 * alles netto (Eingangsrechnungen beim Kleinunternehmer brutto), jede Rechnung genau einmal, egal ob bezahlt – dieselbe Menge wie die Rechnungsübersicht.
 * <ul>
 *   <li>Monatswerte (Umsatz, Eingangsrechnungen, Löhne) für Januar bis zum gewählten Monat:
 *       {@link ErfolgsanalyseMonate}.</li>
 *   <li>Kategorien, Kategorie-Performance, Orte und Top-Kunden: das ganze Jahr oder nur der gewählte
 *       Monat ({@link KategorieAnzahlRechnung}, {@link KategoriePerformanceRechnung},
 *       {@link OrtHeatmapRechnung}, {@link TopKundenRechnung}).</li>
 *   <li>Konversion der Anfragen: {@link KonversionRechnung}.</li>
 * </ul>
 * Rechte (Lohn, Finanzen) entscheidet der Aufrufer {@link ErfolgsanalyseAbfrage}. Nichts wird gespeichert.
 */
@Service
public class ErfolgsanalyseStatistik {

    private final ErfolgsanalyseRechnungen rechnungen;
    private final ErfolgsanalyseMonate monate;
    private final KonversionRechnung konversion;
    private final Nettopreise nettopreise;

    public ErfolgsanalyseStatistik(ErfolgsanalyseRechnungen rechnungen, ErfolgsanalyseMonate monate,
            KonversionRechnung konversion, Nettopreise nettopreise) {
        this.rechnungen = rechnungen;
        this.monate = monate;
        this.konversion = konversion;
        this.nettopreise = nettopreise;
    }

    /**
     * Lesende Transaktion, damit Projekt-Kategorien, Zeitbuchungen und Material der Projekte nachgeladen
     * werden können.
     *
     * @param monat   {@code null} = ganzes Jahr, sonst Monatswerte bis zu diesem Monat und die übrigen
     *                Auswertungen nur für diesen Monat
     * @param mitLohn Aufrufer darf Lohnzahlen sehen
     */
    @Transactional(readOnly = true)
    public UmsatzStatistikDto berechne(int jahr, Integer monat, boolean mitLohn) {
        List<UmsatzRechnung> dieses = rechnungen.imJahr(jahr);
        List<UmsatzRechnung> vorjahr = rechnungen.imJahr(jahr - 1);
        List<UmsatzRechnung> zeitraum = nurMonat(dieses, monat);
        List<UmsatzRechnung> zeitraumVorjahr = nurMonat(vorjahr, monat);

        ProjektNettopreise jeProjekt = nettopreise.fuerProjekte(Stream.concat(zeitraum.stream(), zeitraumVorjahr.stream())
                .map(UmsatzRechnung::projekt).filter(Objects::nonNull).map(Projekt::getId).toList());

        UmsatzStatistikDto dto = new UmsatzStatistikDto();
        dto.setKategorien(KategorieAnzahlRechnung.berechne(zeitraum, zeitraumVorjahr));
        monate.fuelle(dto, jahr, monat, dieses, vorjahr, mitLohn);
        dto.setKonversion(konversion.fuer(jahr));
        dto.setOrtHeatmap(OrtHeatmapRechnung.berechne(zeitraum));
        dto.setKategoriePerformance(KategoriePerformanceRechnung.berechne(zeitraum, zeitraumVorjahr, jeProjekt));
        dto.setTopKunden(TopKundenRechnung.berechne(zeitraum, jeProjekt));
        return dto;
    }

    private static List<UmsatzRechnung> nurMonat(List<UmsatzRechnung> rechnungen, Integer monat) {
        if (monat == null) {
            return rechnungen;
        }
        return rechnungen.stream().filter(r -> r.imMonat(monat)).toList();
    }
}
