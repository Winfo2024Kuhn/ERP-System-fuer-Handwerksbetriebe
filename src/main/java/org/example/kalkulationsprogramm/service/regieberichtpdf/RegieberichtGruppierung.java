package org.example.kalkulationsprogramm.service.regieberichtpdf;

import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Gruppiert und sortiert die Zeitbuchungen eines Regieberichts. Reine Logik ohne Spring,
 * Datenbank und PDF; gezeichnet wird in {@code ProjektAuswertungPdfService}.
 */
public final class RegieberichtGruppierung {

    private RegieberichtGruppierung() {
    }

    /** Buchungen je Gruppenüberschrift, Gruppen alphabetisch, Buchungen in der übergebenen Reihenfolge. */
    public static Map<String, List<Zeitbuchung>> gruppiere(List<Zeitbuchung> buchungen, String groupBy) {
        Map<String, List<Zeitbuchung>> gruppen = buchungen.stream()
                .collect(Collectors.groupingBy(b -> resolveGroupKey(b, groupBy)));
        Map<String, List<Zeitbuchung>> sortierteGruppen = new LinkedHashMap<>();
        gruppen.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> sortierteGruppen.put(e.getKey(), e.getValue()));
        return sortierteGruppen;
    }

    /** Überschrift der Gruppe, in die eine Buchung gehört; fehlende Angaben bekommen einen festen Ersatztext. */
    static String resolveGroupKey(Zeitbuchung b, String groupBy) {
        return switch (groupBy) {
            case "qualifikation" -> b.getMitarbeiter() != null && b.getMitarbeiter().getQualifikation() != null
                    ? b.getMitarbeiter().getQualifikation().getBezeichnung()
                    : "Keine Qualifikation";
            case "mitarbeiter" -> b.getMitarbeiter() != null
                    ? b.getMitarbeiter().getVorname() + " " + b.getMitarbeiter().getNachname()
                    : "Unbekannter Mitarbeiter";
            case "datum" -> b.getStartZeit() != null
                    ? b.getStartZeit().toLocalDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                    : "Kein Datum";
            case "produktkategorie" -> b.getProjektProduktkategorie() != null
                    && b.getProjektProduktkategorie().getProduktkategorie() != null
                    ? buildKategoriePfad(b.getProjektProduktkategorie().getProduktkategorie())
                    : "Keine Kategorie";
            default -> // arbeitsgang
                b.getArbeitsgangStundensatz() != null && b.getArbeitsgangStundensatz().getArbeitsgang() != null
                        ? b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung()
                        : (b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : "Sonstiges");
        };
    }

    /** Name der Gruppierung für den Untertitel; unbekannte Werte gelten als Arbeitsgang. */
    public static String groupByLabel(String groupBy) {
        return switch (groupBy) {
            case "qualifikation" -> "Qualifikation";
            case "mitarbeiter" -> "Mitarbeiter";
            case "datum" -> "Datum";
            case "produktkategorie" -> "Produktkategorie";
            default -> "Arbeitsgang";
        };
    }

    /** Kategorie mit allen übergeordneten, z. B. „Geländer/Edelstahl“; ohne Kategorie „–“. */
    public static String buildKategoriePfad(Produktkategorie kategorie) {
        if (kategorie == null) return "–";
        Deque<String> parts = new ArrayDeque<>();
        Produktkategorie current = kategorie;
        while (current != null) {
            parts.addFirst(current.getBezeichnung());
            current = current.getUebergeordneteKategorie();
        }
        return String.join("/", parts);
    }

    /** Aufsteigende Sortierung innerhalb einer Gruppe; ohne oder mit unbekannter Spalte nach Datum. */
    public static Comparator<Zeitbuchung> buildComparator(String sortField) {
        return switch (sortField == null ? "datum" : sortField) {
            case "mitarbeiter" -> Comparator.comparing(
                    b -> b.getMitarbeiter() != null
                            ? b.getMitarbeiter().getNachname() + " " + b.getMitarbeiter().getVorname() : "",
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "arbeitsgang" -> Comparator.comparing(
                    b -> b.getArbeitsgangStundensatz() != null
                            && b.getArbeitsgangStundensatz().getArbeitsgang() != null
                            ? b.getArbeitsgangStundensatz().getArbeitsgang().getBeschreibung()
                            : (b.getArbeitsgang() != null ? b.getArbeitsgang().getBeschreibung() : ""),
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case "dauer" -> Comparator.comparing(b -> {
                if (b.getStartZeit() == null || b.getEndeZeit() == null) return 0L;
                return Duration.between(b.getStartZeit(), b.getEndeZeit()).toMinutes();
            }, Comparator.nullsLast(Comparator.naturalOrder()));
            case "produktkategorie" -> Comparator.comparing(
                    b -> b.getProjektProduktkategorie() != null
                            && b.getProjektProduktkategorie().getProduktkategorie() != null
                            ? buildKategoriePfad(b.getProjektProduktkategorie().getProduktkategorie()) : "",
                    Comparator.nullsLast(Comparator.naturalOrder()));
            default -> // datum
                Comparator.comparing(b -> b.getStartZeit(),
                        Comparator.nullsLast(Comparator.naturalOrder()));
        };
    }
}
