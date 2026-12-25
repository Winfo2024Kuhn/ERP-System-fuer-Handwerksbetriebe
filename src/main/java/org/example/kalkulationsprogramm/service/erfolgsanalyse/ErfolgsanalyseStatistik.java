package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.List;

import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.service.nachkalkulation.ProjektNachkalkulationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rechnet die Zahlen der Erfolgsanalyse aus den gestellten Rechnungen ({@link ErfolgsanalyseRechnungen}):
 * alles netto (Eingangsrechnungen beim Kleinunternehmer brutto), jede Rechnung genau einmal, egal ob bezahlt – dieselbe Menge wie die Rechnungsübersicht.
 * <ul>
 *   <li>Monatswerte (Umsatz, Eingangsrechnungen, Löhne) für Januar bis zum gewählten Monat:
 *       {@link ErfolgsanalyseMonate}.</li>
 *   <li>Kategorien, Orte und Top-Kunden: das ganze Jahr oder nur der gewählte Monat
 *       ({@link KategorieAnzahlRechnung}, {@link OrtHeatmapRechnung}, {@link TopKundenRechnung}). Das Ergebnis
 *       der Top-Kunden kommt aus {@link ProjektNachkalkulationService}.</li>
 *   <li>Konversion der Anfragen: {@link KonversionRechnung}.</li>
 * </ul>
 * Rechte (Lohn, Finanzen) entscheidet der Aufrufer {@link ErfolgsanalyseAbfrage}. Nichts wird gespeichert.
 */
@Service
public class ErfolgsanalyseStatistik {

    private final ErfolgsanalyseRechnungen rechnungen;
    private final ErfolgsanalyseMonate monate;
    private final KonversionRechnung konversion;
    private final ProjektNachkalkulationService nachkalkulation;

    public ErfolgsanalyseStatistik(ErfolgsanalyseRechnungen rechnungen, ErfolgsanalyseMonate monate,
            KonversionRechnung konversion, ProjektNachkalkulationService nachkalkulation) {
        this.rechnungen = rechnungen;
        this.monate = monate;
        this.konversion = konversion;
        this.nachkalkulation = nachkalkulation;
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

        UmsatzStatistikDto dto = new UmsatzStatistikDto();
        dto.setKategorien(KategorieAnzahlRechnung.berechne(zeitraum, zeitraumVorjahr));
        monate.fuelle(dto, jahr, monat, dieses, vorjahr, mitLohn);
        dto.setKonversion(konversion.fuer(jahr));
        dto.setOrtHeatmap(OrtHeatmapRechnung.berechne(zeitraum));
        dto.setTopKunden(TopKundenRechnung.berechne(zeitraum, nachkalkulation::fuerProjekte));
        return dto;
    }

    private static List<UmsatzRechnung> nurMonat(List<UmsatzRechnung> rechnungen, Integer monat) {
        if (monat == null) {
            return rechnungen;
        }
        return rechnungen.stream().filter(r -> r.imMonat(monat)).toList();
    }
}
