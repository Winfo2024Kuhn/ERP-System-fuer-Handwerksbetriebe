package org.example.kalkulationsprogramm.service.organigramm;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBekannt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarte;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Was der Nutzer beim letzten Speichern gesehen hatte. Gegen {@code mitarbeiter} und {@code abteilungen} meldet die Glocke
 * Änderungen; was darin fehlt oder zu viel ist, hat noch niemand gesehen und bleibt gemeldet. Die Namen
 * zeigen Karten weiter an, deren Abteilung oder Position es nicht mehr gibt. Namen von Mitarbeitern stehen hier bewusst
 * nicht, nur ihre Rolle.
 *
 * @param mitarbeiter     Mitarbeiter, die der Nutzer als aktiv kennt
 * @param abteilungen     Abteilungen, die der Nutzer als vorhanden kennt
 * @param abteilungNamen  Namen der Abteilungen auf dem Blatt
 * @param positionNamen   Namen der Positionen auf dem Blatt
 * @param rollen          Position der Personen auf dem Blatt, nach Mitarbeiter-ID
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OrganigrammMerker(Set<Long> mitarbeiter, Set<Long> abteilungen, Map<Long, String> abteilungNamen,
        Map<Long, String> positionNamen, Map<Long, String> rollen) {

    static final OrganigrammMerker LEER = new OrganigrammMerker(Set.of(), Set.of(), Map.of(), Map.of(), Map.of());

    /**
     * @param namen   liefert Namen von allem, was es heute nicht mehr gibt
     * @param vorher  gilt weiter, wo {@code bekannt} keine Angabe macht
     * @param bekannt was der Nutzer vor sich hatte, {@code null} = keine Angabe
     */
    static OrganigrammMerker aus(OrganigrammInhalt blatt, OrganigrammStammdaten heute, OrganigrammMerker namen,
            OrganigrammMerker vorher, OrganigrammBekannt bekannt) {
        OrganigrammBekannt gesehen = bekannt == null ? OrganigrammBekannt.KEINE_ANGABE : bekannt;
        Set<Long> aktive = heute.aktive().stream().map(OrganigrammStammdaten.Person::id).collect(Collectors.toSet());
        Map<Long, String> rollen = namen(blatt, OrganigrammKarte::mitarbeiterId, id -> {
            OrganigrammStammdaten.Person p = heute.personen().get(id);
            return p != null ? p.positionName() : namen.rollen().get(id);
        });
        return new OrganigrammMerker(
                gesehen(gesehen.mitarbeiterIds(), vorher.mitarbeiter(), ids(blatt, OrganigrammKarte::mitarbeiterId), aktive),
                gesehen(gesehen.abteilungIds(), vorher.abteilungen(), ids(blatt, OrganigrammKarte::abteilungId),
                        heute.abteilungen().keySet()),
                namen(blatt, OrganigrammKarte::abteilungId,
                        id -> heute.abteilungen().getOrDefault(id, namen.abteilungNamen().get(id))),
                namen(blatt, OrganigrammKarte::positionId,
                        id -> heute.positionen().getOrDefault(id, namen.positionNamen().get(id))),
                rollen);
    }

    /**
     * Was heute da ist und auf dem Blatt steht, ist immer gesehen. Was auf dem Blatt steht, laut {@code bekannt} noch da
     * war und heute fehlt, bleibt gemerkt: Es fiel nach dem Laden weg, und die Glocke soll es weiter melden.
     */
    private static Set<Long> gesehen(List<Long> bekannt, Set<Long> vorher, Set<Long> aufDemBlatt, Set<Long> heute) {
        Set<Long> gesehen = new HashSet<>();
        if (bekannt == null) {
            gesehen.addAll(vorher);
        } else {
            bekannt.stream().filter(id -> heute.contains(id) || aufDemBlatt.contains(id)).forEach(gesehen::add);
        }
        aufDemBlatt.stream().filter(heute::contains).forEach(gesehen::add);
        return gesehen;
    }

    private static Set<Long> ids(OrganigrammInhalt blatt, Function<OrganigrammKarte, Long> id) {
        return blatt.karten().stream().map(id).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /** Die Namen aus einem festgehaltenen Stand, damit sie beim Wiederherstellen nicht verloren gehen. */
    static OrganigrammMerker ausStand(OrganigrammAnzeige stand) {
        Map<Long, String> abteilungen = new HashMap<>();
        Map<Long, String> positionen = new HashMap<>();
        Map<Long, String> rollen = new HashMap<>();
        for (OrganigrammKarteAnzeige k : stand.karten()) {
            if (k.abteilungId() != null && k.stammName() != null) {
                abteilungen.put(k.abteilungId(), k.stammName());
            }
            if (k.stammRolle() != null) {
                if (k.positionId() != null) {
                    positionen.put(k.positionId(), k.stammRolle());
                } else if (k.mitarbeiterId() != null) {
                    rollen.put(k.mitarbeiterId(), k.stammRolle());
                }
            }
        }
        return new OrganigrammMerker(Set.of(), Set.of(), abteilungen, positionen, rollen);
    }

    private static Map<Long, String> namen(OrganigrammInhalt blatt, Function<OrganigrammKarte, Long> id,
            Function<Long, String> name) {
        Map<Long, String> ergebnis = new HashMap<>();
        blatt.karten().stream().map(id).filter(Objects::nonNull).forEach(i -> {
            String wert = name.apply(i);
            if (wert != null) {
                ergebnis.put(i, wert);
            }
        });
        return ergebnis;
    }
}
