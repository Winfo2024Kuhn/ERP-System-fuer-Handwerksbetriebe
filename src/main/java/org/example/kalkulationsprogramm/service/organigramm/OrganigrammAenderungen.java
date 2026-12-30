package org.example.kalkulationsprogramm.service.organigramm;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;
import org.example.kalkulationsprogramm.service.organigramm.OrganigrammStammdaten.Person;

/**
 * Was sich seit dem letzten Speichern in den Stammdaten getan hat. Gemeinsame Quelle für die Glocke und den Hinweis im
 * Editor. Rein.
 */
public record OrganigrammAenderungen(List<IdName> neueMitarbeiter, List<Unbesetzt> unbesetzt,
        List<IdName> neueAbteilungen, List<IdName> entfalleneAbteilungen) {

    /**
     * Eine Stelle auf dem Blatt, deren Inhaber beim Speichern noch aktiv war.
     *
     * @param rolle {@code null}, wenn keine bekannt ist
     * @param seit  wann auf nicht aktiv gestellt, {@code null}, wenn der Mitarbeiter gelöscht wurde
     */
    public record Unbesetzt(Long mitarbeiterId, String rolle, LocalDateTime seit) {
    }

    /** @param blatt mit heutigen Namen */
    static OrganigrammAenderungen seit(OrganigrammMerker merker, OrganigrammAnzeige blatt, OrganigrammStammdaten heute) {
        Set<Long> aufDemBlatt = blatt.karten().stream().map(OrganigrammKarteAnzeige::mitarbeiterId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        List<IdName> neue = heute.aktive().stream()
                .filter(p -> !merker.mitarbeiter().contains(p.id()) && !aufDemBlatt.contains(p.id()))
                .map(p -> new IdName(p.id(), p.name())).toList();
        List<Unbesetzt> unbesetzt = blatt.karten().stream()
                .filter(k -> k.mitarbeiterId() != null && k.offen() && merker.mitarbeiter().contains(k.mitarbeiterId()))
                .map(k -> new Unbesetzt(k.mitarbeiterId(), k.anzeigeRolle(), seit(heute, k.mitarbeiterId())))
                .distinct().toList();
        List<IdName> neueAbteilungen = heute.abteilungenAlsListe().stream()
                .filter(a -> !merker.abteilungen().contains(a.id())).toList();
        List<IdName> entfallen = blatt.karten().stream()
                .filter(k -> k.abteilungId() != null && k.stammFehlt() && merker.abteilungen().contains(k.abteilungId()))
                .map(k -> new IdName(k.abteilungId(), k.stammName())).distinct().toList();
        return new OrganigrammAenderungen(neue, unbesetzt, neueAbteilungen, entfallen);
    }

    private static LocalDateTime seit(OrganigrammStammdaten heute, Long mitarbeiterId) {
        Person p = heute.personen().get(mitarbeiterId);
        return p == null ? null : p.seit();
    }

    /** Personen, nicht Stellen: Wer zwei Karten hat, zählt einmal. */
    public int anzahlAusgeschieden() {
        return (int) unbesetzt.stream().map(Unbesetzt::mitarbeiterId).distinct().count();
    }
}
