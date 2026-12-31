package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.BelegnetzRepository.Kante;
import org.example.kalkulationsprogramm.repository.BelegnetzRepository.Knoten;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.example.kalkulationsprogramm.service.fassung.Fassungen.Beleg;

/**
 * Ein geladener Ausschnitt der Verknüpfungen zwischen Bestellungen, Lieferscheinen und Rechnungen. Sagt, welche
 * Lieferungen zu einer Rechnung gehören (docs/WARENEINGANG_BUERO.md). Lädt nichts nach; das macht
 * {@link BelegnetzLader}.
 */
final class Belegnetz {

    private final Map<Long, Knoten> knoten = new HashMap<>();
    /** Nur geladene Dokumente haben einen Eintrag, auch wenn er leer ist. */
    private final Map<Long, Set<Long>> nachbarn = new HashMap<>();
    private Map<Long, Long> bestaetigt = Map.of();

    /**
     * @param direkt      {@code false} = nur über die Bestellung
     * @param lieferungen jede einmal, älteste zuerst; auch Doppel mit gleicher Nummer
     */
    record Lieferungen(boolean direkt, Set<Long> ids) {
    }

    void nimmAuf(Collection<Long> geladen, Collection<Kante> kanten) {
        geladen.forEach(id -> nachbarn.computeIfAbsent(id, i -> new LinkedHashSet<>()));
        for (Kante k : kanten) {
            knoten.putIfAbsent(k.nachId(), k.nach());
            nachbarn.get(k.von()).add(k.nachId());
        }
    }

    void nimmAuf(Collection<Knoten> dokumente) {
        dokumente.forEach(d -> knoten.putIfAbsent(d.id(), d));
    }

    void merkeErsetzungen(Map<Long, Long> altZuNeu) {
        bestaetigt = altZuNeu;
    }

    boolean istGeladen(Long id) {
        return nachbarn.containsKey(id);
    }

    Knoten knoten(Long id) {
        return knoten.get(id);
    }

    Set<Long> alle(LieferantDokumentTyp typ) {
        return knoten.values().stream().filter(k -> k.typ() == typ).map(Knoten::id).collect(Collectors.toSet());
    }

    /** Unmittelbar verknüpfte Dokumente einer Art, älteste zuerst. */
    List<Long> verknuepfte(Long id, LieferantDokumentTyp typ) {
        return nachbarn.getOrDefault(id, Set.of()).stream().filter(n -> knoten.get(n).typ() == typ).sorted().toList();
    }

    Lieferungen lieferungenZu(Long rechnungId) {
        List<Long> direkt = verknuepfte(rechnungId, LieferantDokumentTyp.LIEFERSCHEIN);
        if (!direkt.isEmpty()) {
            return new Lieferungen(true, new LinkedHashSet<>(direkt));
        }
        return new Lieferungen(false, new LinkedHashSet<>(lieferungenDerBestellung(rechnungId)));
    }

    /**
     * Alle Lieferungen der geltenden Bestellung, älteste zuerst. Hängt die Rechnung nur an Lieferscheinen, zählt deren
     * Bestellung. Leer, wenn es keine oder mehrere sind.
     */
    List<Long> lieferungenDerBestellung(Long rechnungId) {
        return bestellungZu(rechnungId).stream().flatMap(b -> b.fassungen().stream())
                .flatMap(ab -> verknuepfte(ab, LieferantDokumentTyp.LIEFERSCHEIN).stream())
                .distinct().sorted().toList();
    }

    /** Die geltende Auftragsbestätigung dieser Rechnung, wenn es genau eine ist. */
    Optional<Long> geltendeBestellung(Long rechnungId) {
        return bestellungZu(rechnungId).map(GeltendeBestellung.Auswahl::geltende);
    }

    private Optional<GeltendeBestellung.Auswahl> bestellungZu(Long rechnungId) {
        List<Long> abs = verknuepfte(rechnungId, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG);
        if (abs.isEmpty()) {
            abs = verknuepfte(rechnungId, LieferantDokumentTyp.LIEFERSCHEIN).stream()
                    .flatMap(l -> verknuepfte(l, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG).stream()).distinct()
                    .toList();
        }
        return bestellungAus(abs);
    }

    /** Die Gegenrichtung zu {@link #lieferungenZu}, älteste zuerst. Ein anderes Exemplar der Lieferung zählt auch. */
    List<Long> rechnungenZu(Long lieferungId) {
        Set<Long> exemplare = exemplare(lieferungId);
        return rechnungenAn(exemplare).stream()
                .filter(r -> lieferungenZu(r).ids().stream().anyMatch(exemplare::contains)).sorted().toList();
    }

    /** Diese Lieferung und alle an derselben Bestellung mit gleicher Nummer. */
    private Set<Long> exemplare(Long lieferungId) {
        String nummer = nummernSchluessel(lieferungId);
        Set<Long> ergebnis = new LinkedHashSet<>(List.of(lieferungId));
        verknuepfte(lieferungId, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG).stream()
                .flatMap(ab -> verbundene(ab).stream())
                .flatMap(ab -> verknuepfte(ab, LieferantDokumentTyp.LIEFERSCHEIN).stream())
                .filter(l -> nummernSchluessel(l).equals(nummer)).forEach(ergebnis::add);
        return ergebnis;
    }

    /** Von Dokumenten mit gleicher Nummer nur das erste. */
    List<Long> ohneDoppel(List<Long> ids) {
        Set<String> gesehen = new HashSet<>();
        return ids.stream().filter(id -> gesehen.add(nummernSchluessel(id))).toList();
    }

    private String nummernSchluessel(Long id) {
        return nummernSchluessel(knoten.get(id).nummer(), id);
    }

    /** Rechnungen an einer dieser Lieferungen oder an der Bestellung dahinter. */
    Set<Long> rechnungenAn(Collection<Long> lieferungen) {
        Set<Long> ergebnis = new LinkedHashSet<>();
        Set<Long> bestellungen = new LinkedHashSet<>();
        for (Long lieferung : lieferungen) {
            ergebnis.addAll(verknuepfte(lieferung, LieferantDokumentTyp.RECHNUNG));
            verknuepfte(lieferung, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG)
                    .forEach(ab -> bestellungen.addAll(verbundene(ab)));
        }
        bestellungen.forEach(ab -> ergebnis.addAll(verknuepfte(ab, LieferantDokumentTyp.RECHNUNG)));
        return ergebnis;
    }

    /** Die eine Bestellung hinter diesen ABs mit allen Fassungen; leer, wenn es keine oder mehrere sind. */
    private Optional<GeltendeBestellung.Auswahl> bestellungAus(List<Long> direkt) {
        Set<Long> alle = new LinkedHashSet<>();
        direkt.forEach(ab -> alle.addAll(verbundene(ab)));
        if (!alle.stream().allMatch(this::istGeladen)) {
            return Optional.empty();
        }
        List<Beleg> belege = alle.stream().map(knoten::get)
                .map(k -> new Beleg(k.id(), k.typ(), k.nummer(), k.datum())).toList();
        return GeltendeBestellung.entscheide(direkt, belege, bestaetigt);
    }

    /** Die Auftragsbestätigung und alle, die über andere mit ihr verbunden sind. */
    private Set<Long> verbundene(Long ab) {
        Set<Long> gesehen = new LinkedHashSet<>();
        List<Long> offen = new ArrayList<>(List.of(ab));
        while (!offen.isEmpty()) {
            Long id = offen.removeLast();
            if (gesehen.add(id)) {
                offen.addAll(verknuepfte(id, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG));
            }
        }
        return gesehen;
    }

    /** Gleiche Nummer = dasselbe Papier. Ohne Nummer ist jedes Dokument für sich. */
    static String nummernSchluessel(String nummer, Long id) {
        return nummer == null || nummer.isBlank() ? "#" + id : nummer.strip().toLowerCase(Locale.ROOT);
    }
}
