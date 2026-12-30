package org.example.kalkulationsprogramm.service.wareneingang;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.repository.BelegnetzRepository.Knoten;

/**
 * Auf welche Lieferungen darf eine Rechnung zugreifen, wenn geprüft wird, ob alle berechnete Ware da ist, und welche
 * älteren Rechnungen greifen vorher zu (docs/WARENEINGANG_BUERO.md, Grund WARE_FEHLT)? Reine Rechnung auf dem
 * {@link Belegnetz}; die Mengen verteilt {@link Warenverteilung}.
 *
 * <p>Einer Rechnung gehören ihre eigenen Lieferscheine und dazu alle ihrer Bestellung, die an keiner anderen Rechnung
 * hängen: Eine Nachlieferung verknüpft niemand von Hand mit der alten Rechnung.
 *
 * <p>Eine andere Rechnung mit verknüpfter Gutschrift zählt nicht: Sie nimmt keine Ware und hält keinen Lieferschein.
 */
final class Rechnungsreihe {

    private static final Comparator<Knoten> AELTESTE_ZUERST = Comparator
            .comparing(Rechnungsreihe::tag, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Knoten::eingang, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Knoten::id);

    private final Belegnetz netz;
    /** Lieferungen je Nummer: Mail und Papier desselben Lieferscheins sind eine. */
    private final Map<String, Set<Long>> jeNummer = new LinkedHashMap<>();
    private final Knoten rechnung;
    private final List<Knoten> aeltere;
    /** Nummern der anderen Rechnungen, zu denen es eine Gutschrift gibt, egal an welchem Exemplar. */
    private final Set<String> gutgeschrieben;
    private final boolean selbstGutgeschrieben;

    /**
     * @param lieferungen Nummern ({@link Belegnetz#nummernSchluessel}) in der Reihenfolge, in der die Rechnung
     *                    zugreift: erst die eigenen, dann die freien der Bestellung
     */
    record Anspruch(Long rechnungId, List<String> lieferungen) {
    }

    Rechnungsreihe(Belegnetz netz, Long rechnungId) {
        this.netz = netz;
        this.rechnung = netz.knoten(rechnungId);
        Set<Long> umkreis = new LinkedHashSet<>(eigene(rechnungId));
        umkreis.addAll(derBestellung(rechnungId));
        Set<Long> kandidaten = netz.rechnungenAn(umkreis);
        this.gutgeschrieben = Stream.concat(Stream.of(rechnungId), kandidaten.stream())
                .filter(r -> !netz.verknuepfte(r, LieferantDokumentTyp.GUTSCHRIFT).isEmpty())
                .map(r -> schluessel(netz.knoten(r))).collect(Collectors.toSet());
        this.selbstGutgeschrieben = gutgeschrieben.remove(schluessel(rechnung));
        this.aeltere = aeltere(kandidaten);
        aeltere.forEach(r -> umkreis.addAll(eigene(r.id())));
        umkreis.forEach(l -> jeNummer.computeIfAbsent(nummer(l), n -> new LinkedHashSet<>()).add(l));
    }

    /** Zu dieser Rechnung gibt es eine Gutschrift, egal an welchem Exemplar. */
    boolean selbstGutgeschrieben() {
        return selbstGutgeschrieben;
    }

    Anspruch eigener() {
        return anspruch(rechnung);
    }

    /** Älteste zuerst, dieselbe Rechnungsnummer nur einmal; auch solche, für die keine Lieferung mehr übrig ist. */
    List<Anspruch> frueherer() {
        return aeltere.stream().map(this::anspruch).toList();
    }

    /** Alle Dokumente hinter den Nummern, auch Doppel. */
    Set<Long> dokumente(Collection<Anspruch> ansprueche) {
        return ansprueche.stream().flatMap(a -> a.lieferungen().stream()).flatMap(n -> jeNummer.get(n).stream())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    private List<Knoten> aeltere(Collection<Long> kandidaten) {
        Set<String> nummern = new HashSet<>(gutgeschrieben);
        nummern.add(schluessel(rechnung));
        List<Knoten> ergebnis = new ArrayList<>();
        // Von zwei Exemplaren derselben Rechnung zählt das mit den Lieferscheinen.
        kandidaten.stream().map(netz::knoten).filter(k -> AELTESTE_ZUERST.compare(k, rechnung) < 0)
                .sorted(Comparator.comparing((Knoten k) -> eigene(k.id()).isEmpty()).thenComparing(Knoten::id))
                .filter(k -> nummern.add(schluessel(k))).forEach(ergebnis::add);
        ergebnis.sort(AELTESTE_ZUERST);
        return ergebnis;
    }

    private Anspruch anspruch(Knoten re) {
        Set<String> nummern = new LinkedHashSet<>();
        // Was sich mehrere Rechnungen teilen, kommt zuletzt dran: Es soll für die anderen reichen.
        eigene(re.id()).stream().map(this::nummer).distinct()
                .sorted(Comparator.comparing(n -> rechnungenAn(n).size())).forEach(nummern::add);
        derBestellung(re.id()).stream().map(this::nummer)
                .filter(n -> jeNummer.containsKey(n) && Set.of(schluessel(re)).containsAll(rechnungenAn(n)))
                .forEach(nummern::add);
        return new Anspruch(re.id(), List.copyOf(nummern));
    }

    /** Nummern der Rechnungen unmittelbar an dieser Lieferung, ohne gutgeschriebene. */
    private Set<String> rechnungenAn(String lieferung) {
        return jeNummer.get(lieferung).stream()
                .flatMap(l -> netz.verknuepfte(l, LieferantDokumentTyp.RECHNUNG).stream()).map(netz::knoten)
                .map(Rechnungsreihe::schluessel).filter(n -> !gutgeschrieben.contains(n)).collect(Collectors.toSet());
    }

    private List<Long> eigene(Long rechnungId) {
        return netz.verknuepfte(rechnungId, LieferantDokumentTyp.LIEFERSCHEIN);
    }

    /** Leer, wenn die Bestellung nicht eindeutig ist. */
    private List<Long> derBestellung(Long rechnungId) {
        return netz.lieferungenDerBestellung(rechnungId);
    }

    private String nummer(Long lieferung) {
        return schluessel(netz.knoten(lieferung));
    }

    private static String schluessel(Knoten k) {
        return Belegnetz.nummernSchluessel(k.nummer(), k.id());
    }

    private static LocalDate tag(Knoten k) {
        return k.datum() != null || k.eingang() == null ? k.datum() : k.eingang().toLocalDate();
    }
}
