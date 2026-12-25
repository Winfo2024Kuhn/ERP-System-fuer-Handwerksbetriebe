package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.dto.Projekt.KategorieUmsatzVergleichDto;

/**
 * Wie viele Projekte je Oberkategorie abgerechnet wurden (rein, ohne Spring), Jahr gegen Vorjahr. Gezählt
 * werden die Projekte der gestellten Rechnungen, jedes Projekt je Oberkategorie einmal, auch wenn es mehrere
 * Rechnungen oder Unterkategorien hat. Rechnungen ohne Projekt zählen nicht.
 */
final class KategorieAnzahlRechnung {

    private KategorieAnzahlRechnung() {
    }

    /** Beide Listen bereits auf den gewählten Zeitraum (Jahr oder Monat) begrenzt. */
    static List<KategorieUmsatzVergleichDto> berechne(List<UmsatzRechnung> dieses, List<UmsatzRechnung> vorjahr) {
        Map<String, Produktkategorie> kategorien = new HashMap<>();
        Map<String, Long> jetzt = zaehle(projekte(dieses), kategorien);
        Map<String, Long> davor = zaehle(projekte(vorjahr), kategorien);
        Set<String> namen = new TreeSet<>(jetzt.keySet());
        namen.addAll(davor.keySet());
        return namen.stream().map(name -> {
            KategorieUmsatzVergleichDto dto = new KategorieUmsatzVergleichDto();
            dto.setKategorie(name);
            dto.setDiesesJahr(jetzt.getOrDefault(name, 0L));
            dto.setLetztesJahr(davor.getOrDefault(name, 0L));
            Produktkategorie kategorie = kategorien.get(name);
            if (kategorie != null && kategorie.getVerrechnungseinheit() != null) {
                dto.setVerrechnungseinheit(kategorie.getVerrechnungseinheit().getAnzeigename());
            }
            return dto;
        }).toList();
    }

    /** Projekte der Rechnungen, jedes einmal (nach ID, Projekte ohne ID je Objekt). */
    private static List<Projekt> projekte(List<UmsatzRechnung> rechnungen) {
        Map<Object, Projekt> projekte = new LinkedHashMap<>();
        for (UmsatzRechnung rechnung : rechnungen) {
            Projekt projekt = rechnung.projekt();
            if (projekt != null) {
                projekte.putIfAbsent(projekt.getId() != null ? projekt.getId() : projekt, projekt);
            }
        }
        return List.copyOf(projekte.values());
    }

    /** Zählt je Oberkategorie die Projekte; merkt sich die Kategorie für die Einheit. */
    private static Map<String, Long> zaehle(List<Projekt> projekte, Map<String, Produktkategorie> kategorien) {
        Map<String, Long> anzahl = new HashMap<>();
        for (Projekt projekt : projekte) {
            if (projekt.getProjektProduktkategorien() == null) {
                continue;
            }
            Set<String> namenDesProjekts = new HashSet<>();
            for (ProjektProduktkategorie zuordnung : projekt.getProjektProduktkategorien()) {
                Produktkategorie ober = zuordnung == null ? null
                        : oberkategorie(zuordnung.getProduktkategorie());
                if (ober != null && ober.getBezeichnung() != null && namenDesProjekts.add(ober.getBezeichnung())) {
                    kategorien.putIfAbsent(ober.getBezeichnung(), ober);
                    anzahl.merge(ober.getBezeichnung(), 1L, Long::sum);
                }
            }
        }
        return anzahl;
    }

    /** Geht von einer Kategorie zur obersten Kategorie hoch. */
    private static Produktkategorie oberkategorie(Produktkategorie kategorie) {
        Produktkategorie aktuell = kategorie;
        while (aktuell != null && aktuell.getUebergeordneteKategorie() != null) {
            aktuell = aktuell.getUebergeordneteKategorie();
        }
        return aktuell;
    }
}
