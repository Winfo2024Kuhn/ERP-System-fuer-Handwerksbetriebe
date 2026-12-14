package org.example.kalkulationsprogramm.service.teamkalender;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Fasst Abwesenheitstage zu zusammenhängenden Blöcken zusammen (rein, ohne Spring und
 * Datenbank) – ein Block ist im Team-Kalender ein durchgehender Balken.
 *
 * <ul>
 * <li>Tag mit Urlaubsantrag: Der Block ist der Zeitraum des Antrags ({@code vonDatum}
 * bis {@code bisDatum}); gezählt werden die Tage dieses Antrags.</li>
 * <li>Tag ohne Antrag: lückenlos aufeinanderfolgende Tage ohne Antrag derselben Person
 * mit demselben (sichtbaren) Typ. Tage, die keine Werktage sind (Wochenende,
 * Feiertag), unterbrechen nicht; fehlt ein Werktag dazwischen, beginnt ein neuer
 * Block. Der Block reicht vom ersten bis zum letzten tatsächlich vorhandenen Tag.
 * Antragstage zählen dabei nie mit, damit jeder Tag in genau einem Block liegt.
 * Tage ohne Person bilden je einen eigenen Block.</li>
 * </ul>
 *
 * <p>Was ein Werktag ist, gibt der Aufrufer als {@code istWerktag} vor.
 */
public final class AbwesenheitsBloecke {

    private AbwesenheitsBloecke() {
    }

    /**
     * Ein Abwesenheitstag; {@code typ} ist der für den Betrachter sichtbare Typ.
     * Antrags-Felder sind alle gesetzt oder alle {@code null}.
     */
    public record Tag(long id, Long mitarbeiterId, LocalDate datum, String typ,
            Long antragId, LocalDate antragVon, LocalDate antragBis) {
    }

    /** Zeitraum des Blocks und Anzahl seiner Abwesenheitstage. */
    public record Block(LocalDate von, LocalDate bis, int tage) {
    }

    /**
     * Person und Typ; ohne Person ist jeder Tag seine eigene Gruppe ({@code einzelTag}),
     * damit Tage unbekannter Personen nie zusammenwachsen.
     */
    private record Gruppe(Long mitarbeiterId, String typ, Long einzelTag) {
        static Gruppe von(Tag tag) {
            return new Gruppe(tag.mitarbeiterId(), tag.typ(), tag.mitarbeiterId() == null ? tag.id() : null);
        }
    }

    /** Block je Tag-ID. */
    public static Map<Long, Block> bilde(Collection<Tag> tage, Predicate<LocalDate> istWerktag) {
        Map<Long, Block> ergebnis = new HashMap<>();
        Map<Long, List<Tag>> jeAntrag = new LinkedHashMap<>();
        Map<Gruppe, List<Tag>> ohneAntrag = new LinkedHashMap<>();
        for (Tag tag : tage) {
            if (tag.antragId() != null) {
                jeAntrag.computeIfAbsent(tag.antragId(), k -> new ArrayList<>()).add(tag);
            } else {
                ohneAntrag.computeIfAbsent(Gruppe.von(tag), k -> new ArrayList<>())
                        .add(tag);
            }
        }
        jeAntrag.values().forEach(antragTage -> {
            Tag erster = antragTage.get(0);
            Block block = new Block(erster.antragVon(), erster.antragBis(), antragTage.size());
            antragTage.forEach(t -> ergebnis.put(t.id(), block));
        });
        ohneAntrag.values().forEach(gruppe -> bildeLoseBloecke(gruppe, istWerktag, ergebnis));
        return ergebnis;
    }

    private static void bildeLoseBloecke(List<Tag> gruppe, Predicate<LocalDate> istWerktag,
            Map<Long, Block> ergebnis) {
        List<Tag> sortiert = new ArrayList<>(gruppe);
        sortiert.sort(Comparator.comparing(Tag::datum).thenComparingLong(Tag::id));
        List<Tag> aktuell = new ArrayList<>();
        for (Tag tag : sortiert) {
            if (!aktuell.isEmpty() && fehltWerktag(aktuell.get(aktuell.size() - 1).datum(), tag.datum(), istWerktag)) {
                schliesse(aktuell, ergebnis);
                aktuell = new ArrayList<>();
            }
            aktuell.add(tag);
        }
        if (!aktuell.isEmpty()) {
            schliesse(aktuell, ergebnis);
        }
    }

    /** Liegt zwischen den beiden Tagen (jeweils ausschließlich) ein Werktag? */
    private static boolean fehltWerktag(LocalDate vorher, LocalDate danach, Predicate<LocalDate> istWerktag) {
        for (LocalDate d = vorher.plusDays(1); d.isBefore(danach); d = d.plusDays(1)) {
            if (istWerktag.test(d)) {
                return true;
            }
        }
        return false;
    }

    private static void schliesse(List<Tag> block, Map<Long, Block> ergebnis) {
        Block b = new Block(block.get(0).datum(), block.get(block.size() - 1).datum(), block.size());
        block.forEach(t -> ergebnis.put(t.id(), b));
    }
}
