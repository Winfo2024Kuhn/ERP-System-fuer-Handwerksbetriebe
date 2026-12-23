package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.KategoriePerformanceDto;
import org.example.kalkulationsprogramm.service.steuer.ProjektNettopreise;

/**
 * Umsatz und Ergebnis je Hauptkategorie (rein, ohne Spring), Jahr gegen Vorjahr. Umsatz = Nettosumme der
 * gestellten Rechnungen der Projekte dieser Kategorie (Oberkategorie der ersten Projektkategorie, sonst
 * „Ohne Kategorie“); Stückzahl und Ergebnis der Nachkalkulation zählen jedes Projekt einmal. Nur
 * Rechnungen mit Projekt.
 */
final class KategoriePerformanceRechnung {

    private static final String OHNE_KATEGORIE = "Ohne Kategorie";

    private KategoriePerformanceRechnung() {
    }

    /**
     * Beide Listen bereits auf den gewählten Zeitraum (Jahr oder Monat) begrenzt.
     *
     * @param nettopreise rechnen den Bruttopreis der Projekte auf netto um
     */
    static List<KategoriePerformanceDto> berechne(List<UmsatzRechnung> dieses, List<UmsatzRechnung> vorjahr,
            ProjektNettopreise nettopreise) {
        Map<String, Kategorie> jetzt = jeKategorie(dieses, nettopreise);
        Map<String, Kategorie> davor = jeKategorie(vorjahr, nettopreise);
        Set<String> namen = new TreeSet<>(jetzt.keySet());
        namen.addAll(davor.keySet());
        return namen.stream().map(name -> {
            Kategorie j = jetzt.getOrDefault(name, new Kategorie());
            Kategorie v = davor.getOrDefault(name, new Kategorie());
            KategoriePerformanceDto dto = new KategoriePerformanceDto();
            dto.setKategorieName(name);
            dto.setUmsatz(Math.round(j.umsatz * 100d) / 100d);
            dto.setGewinn(j.gewinn);
            dto.setStueckzahl(j.stueckzahl);
            dto.setUmsatzVorjahr(Math.round(v.umsatz * 100d) / 100d);
            dto.setGewinnVorjahr(v.gewinn);
            dto.setStueckzahlVorjahr(v.stueckzahl);
            return dto;
        }).toList();
    }

    private static Map<String, Kategorie> jeKategorie(List<UmsatzRechnung> rechnungen, ProjektNettopreise nettopreise) {
        Map<String, Kategorie> ergebnis = new LinkedHashMap<>();
        for (UmsatzRechnung rechnung : rechnungen) {
            Projekt projekt = rechnung.projekt();
            if (projekt == null) {
                continue;
            }
            Kategorie kategorie = ergebnis.computeIfAbsent(name(projekt), n -> new Kategorie());
            kategorie.umsatz += rechnung.netto();
            if (projekt.getId() == null || kategorie.projektIds.add(projekt.getId())) {
                kategorie.stueckzahl++;
                kategorie.gewinn += ProjektNachkalkulation.gewinn(projekt, nettopreise);
            }
        }
        return ergebnis;
    }

    private static String name(Projekt projekt) {
        Produktkategorie haupt = ProjektNachkalkulation.hauptkategorie(projekt);
        return haupt == null || haupt.getBezeichnung() == null || haupt.getBezeichnung().isBlank()
                ? OHNE_KATEGORIE : haupt.getBezeichnung();
    }

    private static final class Kategorie {
        private final Set<Long> projektIds = new HashSet<>();
        private double umsatz;
        private double gewinn;
        private long stueckzahl;
    }
}
