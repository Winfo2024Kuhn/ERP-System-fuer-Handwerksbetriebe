package org.example.kalkulationsprogramm.service.organigramm;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.util.NamensReihenfolge;

/**
 * Mitarbeiter (nur Menschen, auch ausgeschiedene), Abteilungen und Positionen, wie sie gerade sind. Einmal je Anfrage
 * gesammelt geladen über {@link OrganigrammStammdatenLader}. Reihenfolge der Maps: nach Name.
 */
public final class OrganigrammStammdaten {

    /**
     * @param seit        wann auf nicht aktiv gestellt, {@code null} bei Aktiven oder wenn nicht bekannt
     * @param abteilungen nach Name sortiert
     */
    public record Person(Long id, String name, boolean aktiv, LocalDateTime seit, Long positionId, String positionName,
            List<IdName> abteilungen, boolean geschaeftsfuehrung) {
    }

    private final Map<Long, Person> personen;
    private final Map<Long, String> abteilungen;
    private final Map<Long, String> positionen;

    public OrganigrammStammdaten(List<Person> personen, List<IdName> abteilungen, List<IdName> positionen) {
        this.personen = personen.stream().sorted((a, b) -> NamensReihenfolge.vergleiche(a.name(), b.name()))
                .collect(Collectors.toMap(Person::id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
        this.abteilungen = nachName(abteilungen);
        this.positionen = nachName(positionen);
    }

    private static Map<Long, String> nachName(List<IdName> eintraege) {
        return eintraege.stream().sorted((a, b) -> NamensReihenfolge.vergleiche(a.name(), b.name()))
                .collect(Collectors.toMap(IdName::id, IdName::name, (a, b) -> a, LinkedHashMap::new));
    }

    Map<Long, Person> personen() {
        return personen;
    }

    List<Person> aktive() {
        return personen.values().stream().filter(Person::aktiv).toList();
    }

    Map<Long, String> abteilungen() {
        return abteilungen;
    }

    Map<Long, String> positionen() {
        return positionen;
    }

    List<IdName> abteilungenAlsListe() {
        return alsListe(abteilungen);
    }

    List<IdName> positionenAlsListe() {
        return alsListe(positionen);
    }

    private static List<IdName> alsListe(Map<Long, String> eintraege) {
        return eintraege.entrySet().stream().map(e -> new IdName(e.getKey(), e.getValue())).toList();
    }

    /**
     * Neue Karten dürfen nur auf Vorhandenes zeigen. Was schon gespeichert war, bleibt erlaubt, auch wenn es die Person,
     * Abteilung oder Position inzwischen nicht mehr gibt.
     *
     * @param gespeichert das zuletzt gespeicherte Blatt, {@code null} = noch keins
     */
    void pruefeVerweise(OrganigrammInhalt neu, OrganigrammInhalt gespeichert) {
        pruefe(neu, gespeichert, OrganigrammKarte::mitarbeiterId, personen, "Einen Mitarbeiter");
        pruefe(neu, gespeichert, OrganigrammKarte::abteilungId, abteilungen, "Eine Abteilung");
        pruefe(neu, gespeichert, OrganigrammKarte::positionId, positionen, "Eine Position");
    }

    private static void pruefe(OrganigrammInhalt neu, OrganigrammInhalt gespeichert, Function<OrganigrammKarte, Long> id,
            Map<Long, ?> vorhanden, String was) {
        var bekannt = gespeichert == null ? List.<Long>of()
                : gespeichert.karten().stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
        boolean unbekannt = neu.karten().stream().map(id).filter(Objects::nonNull)
                .anyMatch(i -> !vorhanden.containsKey(i) && !bekannt.contains(i));
        if (unbekannt) {
            throw new UngueltigeEingabeException(was
                    + " auf dem Blatt gibt es nicht mehr. Lösch die Karte oder lade die Seite neu.");
        }
    }
}
