package org.example.kalkulationsprogramm.service.zeitbuchung;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Zeitbuchung;

/**
 * Zeit-Auswertung eines Projekts nach Arbeitsgängen (Antwort von
 * {@code GET /api/zeitverwaltung/auswertung/projekt/{id}}). Rein, ohne Spring: filtert nach
 * Mitarbeiter und Zeitraum (beide Grenzen einschließlich), gruppiert nach Arbeitsgang des Stundensatzes
 * („Nicht zugeordnet“ ohne), summiert Minuten abgeschlossener Buchungen und sortiert absteigend nach
 * Stunden. Stunden je Arbeitsgang auf zwei Stellen kaufmännisch gerundet; die Gesamtstunden sind die
 * Summe dieser gerundeten Werte. Aus dem früheren {@code ZeitverwaltungController} (Issue #451).
 */
public final class ProjektZeitauswertung {

    private static final String NICHT_ZUGEORDNET = "Nicht zugeordnet";
    private static final BigDecimal SECHZIG = new BigDecimal("60");

    private ProjektZeitauswertung() {
    }

    /**
     * @param buchungen     alle Buchungen des Projekts
     * @param von           erster Tag (einschließlich) oder {@code null}
     * @param bis           letzter Tag (einschließlich) oder {@code null}
     * @param mitarbeiterId nur Buchungen dieses Mitarbeiters oder {@code null} für alle
     */
    public static Map<String, Object> auswerten(Long projektId, List<Zeitbuchung> buchungen,
            LocalDate von, LocalDate bis, Long mitarbeiterId) {
        List<Zeitbuchung> gefiltert = buchungen.stream()
                .filter(b -> mitarbeiterId == null
                        || (b.getMitarbeiter() != null && mitarbeiterId.equals(b.getMitarbeiter().getId())))
                .filter(b -> imZeitraum(b, von, bis))
                .toList();

        Map<String, List<Zeitbuchung>> nachArbeitsgang = gefiltert.stream()
                .collect(Collectors.groupingBy(ProjektZeitauswertung::arbeitsgangName));

        List<Map<String, Object>> taetigkeiten = new ArrayList<>();
        BigDecimal gesamtStunden = BigDecimal.ZERO;
        for (Map.Entry<String, List<Zeitbuchung>> eintrag : nachArbeitsgang.entrySet()) {
            Map<String, Object> taetigkeit = taetigkeit(eintrag.getKey(), eintrag.getValue());
            gesamtStunden = gesamtStunden.add((BigDecimal) taetigkeit.get("gesamtStunden"));
            taetigkeiten.add(taetigkeit);
        }
        taetigkeiten.sort((a, b) -> ((BigDecimal) b.get("gesamtStunden"))
                .compareTo((BigDecimal) a.get("gesamtStunden")));

        Map<String, Object> ergebnis = new LinkedHashMap<>();
        ergebnis.put("projektId", projektId);
        if (!gefiltert.isEmpty()) {
            ergebnis.put("projektName", gefiltert.getFirst().getProjekt().getBauvorhaben());
            ergebnis.put("kunde", gefiltert.getFirst().getProjekt().getKunde());
            ergebnis.put("auftragsnummer", gefiltert.getFirst().getProjekt().getAuftragsnummer());
        }
        ergebnis.put("von", von);
        ergebnis.put("bis", bis);
        ergebnis.put("taetigkeiten", taetigkeiten);
        ergebnis.put("gesamtStunden", gesamtStunden);
        ergebnis.put("anzahlBuchungen", gefiltert.size());
        return ergebnis;
    }

    private static String arbeitsgangName(Zeitbuchung b) {
        return b.getArbeitsgangStundensatz() != null && b.getArbeitsgangStundensatz().getArbeitsgang() != null
                ? b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung()
                : NICHT_ZUGEORDNET;
    }

    private static boolean imZeitraum(Zeitbuchung b, LocalDate von, LocalDate bis) {
        if (von == null && bis == null) {
            return true;
        }
        LocalDate datum = b.getStartZeit() != null ? b.getStartZeit().toLocalDate() : null;
        if (datum == null) {
            return false;
        }
        return (von == null || !datum.isBefore(von)) && (bis == null || !datum.isAfter(bis));
    }

    private static Map<String, Object> taetigkeit(String arbeitsgang, List<Zeitbuchung> buchungen) {
        List<Zeitbuchung> sortiert = new ArrayList<>(buchungen);
        sortiert.sort(Comparator.comparing(Zeitbuchung::getStartZeit));

        long gesamtMinuten = 0;
        List<Map<String, Object>> einzelBuchungen = new ArrayList<>();
        for (Zeitbuchung b : sortiert) {
            if (b.getStartZeit() != null && b.getEndeZeit() != null) {
                gesamtMinuten += Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
            }
            einzelBuchungen.add(ZeitbuchungAnzeige.alsMap(b));
        }

        Map<String, Object> taetigkeit = new LinkedHashMap<>();
        taetigkeit.put("arbeitsgang", arbeitsgang);
        taetigkeit.put("anzahlBuchungen", buchungen.size());
        taetigkeit.put("gesamtMinuten", gesamtMinuten);
        taetigkeit.put("gesamtStunden", new BigDecimal(gesamtMinuten).divide(SECHZIG, 2, RoundingMode.HALF_UP));
        taetigkeit.put("buchungen", einzelBuchungen);
        return taetigkeit;
    }
}
