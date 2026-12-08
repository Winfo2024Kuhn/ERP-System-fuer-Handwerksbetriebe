package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.math.BigDecimal;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.BwaUpload;
import org.example.kalkulationsprogramm.dto.Projekt.MonatsumsatzDto;
import org.example.kalkulationsprogramm.dto.Projekt.UmsatzStatistikDto;
import org.example.kalkulationsprogramm.dto.erfolgsanalyse.BwaAbgleichDto;
import org.example.kalkulationsprogramm.repository.BwaUploadRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.festekosten.FesteKostenJeMonat;
import org.example.kalkulationsprogramm.service.finanzen.FinanzenSichtbarkeitService;
import org.example.kalkulationsprogramm.service.lohn.LohnZugriff;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

/**
 * Zahlen der Erfolgsanalyse ({@code GET /api/projekte/umsatz/statistiken}) mit den Rechten des Aufrufers:
 * <ul>
 *   <li>Lohnkosten und fehlende Lohnabrechnungen nur mit Lohnrecht ({@link LohnZugriff}).</li>
 *   <li>Feste Kosten je Monat (Jahr und Vorjahr), offene Kundenrechnungen und der BWA-Abgleich nur mit
 *       Finanzen-Recht ({@link FinanzenSichtbarkeitService}), sonst {@code null}.</li>
 * </ul>
 * Umsatz, Einkauf und Löhne rechnet weiterhin {@link DateiSpeicherService}; die neuen Werte kommen hier
 * dazu, damit der Bestandsdienst nicht weiter wächst. Nichts wird gespeichert.
 */
@Service
public class ErfolgsanalyseAbfrage {

    private final DateiSpeicherService dateiSpeicherService;
    private final LohnZugriff lohnZugriff;
    private final FinanzenSichtbarkeitService finanzen;
    private final FesteKostenJeMonat festeKosten;
    private final ProjektDokumentRepository dokumente;
    private final BwaUploadRepository bwas;

    public ErfolgsanalyseAbfrage(DateiSpeicherService dateiSpeicherService, LohnZugriff lohnZugriff,
            FinanzenSichtbarkeitService finanzen, FesteKostenJeMonat festeKosten, ProjektDokumentRepository dokumente,
            BwaUploadRepository bwas) {
        this.dateiSpeicherService = dateiSpeicherService;
        this.lohnZugriff = lohnZugriff;
        this.finanzen = finanzen;
        this.festeKosten = festeKosten;
        this.dokumente = dokumente;
        this.bwas = bwas;
    }

    /**
     * Bewusst ohne eigene Transaktion: {@code holeUmsatzStatistiken} lief schon vorher ohne und lädt
     * viele Bestandsdaten – eine lesende Klammer darum könnte dort versteckte Schreibzugriffe brechen.
     * Die neuen Abfragen laufen je in ihrer eigenen lesenden Transaktion.
     */
    public UmsatzStatistikDto statistiken(int jahr, Integer monat, Authentication authentication) {
        boolean mitLohn = authentication != null && lohnZugriff.darfLohnSehen(authentication);
        UmsatzStatistikDto dto = dateiSpeicherService.holeUmsatzStatistiken(jahr, monat, mitLohn);
        if (dto == null || authentication == null || !finanzen.darfFinanzenSehen(authentication)) {
            return dto;
        }
        fuelleFesteKosten(dto, jahr);
        dto.setOffeneKundenrechnungen(dokumente.offeneKundenrechnungen());
        dto.setBwaAbgleich(bwaAbgleich(jahr));
        return dto;
    }

    private void fuelleFesteKosten(UmsatzStatistikDto dto, int jahr) {
        if (dto.getMonatsUmsaetze() == null || dto.getMonatsUmsaetze().isEmpty()) {
            return;
        }
        Map<Integer, BigDecimal> dieses = festeKosten.jeMonat(jahr);
        Map<Integer, BigDecimal> vorjahr = festeKosten.jeMonat(jahr - 1);
        for (MonatsumsatzDto m : dto.getMonatsUmsaetze()) {
            m.setFesteKosten(wert(dieses, m.getMonat()));
            m.setFesteKostenVorjahr(wert(vorjahr, m.getMonat()));
        }
    }

    private static Double wert(Map<Integer, BigDecimal> summen, int monat) {
        BigDecimal betrag = summen.get(monat);
        return betrag == null ? 0.0 : betrag.doubleValue();
    }

    private BwaAbgleichDto bwaAbgleich(int jahr) {
        return bwas.findNeuesteAuswertungMitErgebnis(jahr, PageRequest.of(0, 1)).stream().findFirst()
                .map(ErfolgsanalyseAbfrage::abgleich)
                .orElse(null);
    }

    private static BwaAbgleichDto abgleich(BwaUpload bwa) {
        int bisMonat = bwa.getMonat() == null ? 12 : bwa.getMonat();
        return new BwaAbgleichDto(bwa.getJahr(), bisMonat, bwa.getErgebnisVorSteuernKumuliert());
    }
}
