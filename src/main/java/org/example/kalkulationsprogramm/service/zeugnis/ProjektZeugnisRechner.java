package org.example.kalkulationsprogramm.service.zeugnis;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentPosition;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.ZeugnisProjekt;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisTeilRepository;
import org.example.kalkulationsprogramm.repository.ZeugnisZeileRepository;
import org.example.kalkulationsprogramm.service.wareneingang.InBloecken;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Ergebnis;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Stand;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnungen.Auswertung;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Rechnet aus den aktuellen Rechnungen eines Projekts, welche Zeugnisse dazugehören. Gespeichert wird davon nichts:
 * So zieht ein Zeugnis beim Umbuchen mit, und ein spät eingetroffenes erscheint von selbst.
 *
 * <p>Geblättert wird deshalb im Speicher statt in der Datenbank. Die Menge ist auf die Belege des einen Projekts
 * begrenzt, und die Zahl der Abfragen hängt nicht von ihr ab.
 */
@Component
@RequiredArgsConstructor
class ProjektZeugnisRechner {

    private final LieferantDokumentProjektAnteilRepository anteile;
    private final LieferantDokumentPositionRepository positionen;
    private final ZeugnisTeilRepository teile;
    private final ZeugnisZeileRepository zeilen;
    private final ZeugnisProjektRepository hinzugefuegte;
    private final ZeugnisZuordnungen zuordnungen;

    /**
     * Ein Teil im Projektordner.
     *
     * @param zeilen  nur die Zeilen dieses Projekts
     * @param vonHand {@code null}, wenn das Zeugnis über eine Rechnung zum Projekt gehört
     */
    record Eintrag(ZeugnisTeil teil, List<ZeugnisZeile> zeilen, Long lieferscheinId, Long rechnungId,
            ZeugnisProjekt vonHand) {

        LieferantDokument dokument() {
            return teil.getAufteilung().getDokument();
        }
    }

    /** Eine Zeile, die noch jemand ansehen muss: ein Vorschlag, oder es fehlt die Rechnungsposition oder ihr Ziel. */
    record Offen(LieferantDokument dokument, ZeugnisZeile zeile, Ergebnis ergebnis) {
    }

    /**
     * @param eintraege     neueste zuerst
     * @param offen         Zeilen, die eine Position dieses Projekts betreffen könnten
     * @param ohneZeugnis   Rechnungspositionen dieses Projekts ohne Zeugnis und die Menge, die auf das Projekt geht
     * @param rechnungen    alle Rechnungen des Projekts
     */
    record Ergebnisse(List<Eintrag> eintraege, List<Offen> offen, Map<Long, BigDecimal> ohneZeugnis,
            List<Long> rechnungen) {
    }

    Ergebnisse rechne(Long projektId) {
        List<Long> rechnungen = anteile.findeRechnungIds(projektId).stream().sorted().toList();
        ProjektPositionen eigene = eigenePositionen(projektId, rechnungen);
        Auswertung auswertung = zuordnungen.zuRechnungen(rechnungen);
        Map<Long, List<ZeugnisZeile>> jeTeil = zeilenJeTeil(auswertung.belege().keySet());
        List<Eintrag> eintraege = new ArrayList<>();
        List<Offen> offen = new ArrayList<>();
        Set<Long> belegt = new HashSet<>();
        for (ZeugnisTeil teil : InBloecken.lade(auswertung.belege().keySet(), teile::findeSichtbare)) {
            Long dokumentId = teil.getAufteilung().getDokumentId();
            List<Long> relevant = auswertung.belege().get(dokumentId).rechnungen().stream()
                    .filter(rechnungen::contains).toList();
            boolean alles = relevant.stream().anyMatch(r -> !eigene.nachPositionen().contains(r));
            boolean nachPositionen = relevant.stream().anyMatch(eigene.nachPositionen()::contains);
            List<ZeugnisZeile> gezeigt = new ArrayList<>();
            for (ZeugnisZeile zeile : jeTeil.getOrDefault(teil.getId(), List.of())) {
                Ergebnis e = auswertung.zu(dokumentId, zeile);
                // Was sicher ist, gilt auch, wenn an derselben Zeile noch ein Vorschlag offen ist.
                e.positionen().forEach(p -> belegt.add(p.id()));
                if (alles || trifft(e.positionen(), eigene)) {
                    gezeigt.add(zeile);
                }
                boolean vorschlag = e.stand() == Stand.VORSCHLAG && trifft(e.moeglicheRechnungspositionen(), eigene);
                if (vorschlag || nachPositionen && ohneRechnungsposition(e) || betrifftPositionOhneZiel(e, eigene)) {
                    offen.add(new Offen(teil.getAufteilung().getDokument(), zeile, e));
                }
            }
            if (alles || !gezeigt.isEmpty()) {
                eintraege.add(new Eintrag(teil, gezeigt, auswertung.beleg(dokumentId, gezeigt,
                        LieferantDokumentTyp.LIEFERSCHEIN, auswertung.belege().get(dokumentId).lieferscheine()),
                        auswertung.beleg(dokumentId, gezeigt, LieferantDokumentTyp.RECHNUNG, relevant), null));
            }
        }
        eintraege.addAll(vonHand(projektId, eintraege));
        eintraege.sort(Comparator.comparing((Eintrag e) -> datum(e.dokument()),
                Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(e -> e.teil().getId()));
        Map<Long, BigDecimal> ohne = new HashMap<>(eigene.mengen());
        ohne.keySet().removeAll(belegt);
        return new Ergebnisse(eintraege, offen, ohne, rechnungen);
    }

    private Map<Long, List<ZeugnisZeile>> zeilenJeTeil(Set<Long> dokumentIds) {
        return InBloecken.lade(dokumentIds, zeilen::findeZuDokumenten).stream()
                .collect(Collectors.groupingBy(z -> z.getTeil().getId()));
    }

    /**
     * Ohne Position auf der Rechnung weiß niemand, zu welchem ihrer Projekte die Zeile gehört. Sie ist deshalb bei
     * allen offen, sonst fehlte das Zeugnis überall ohne Hinweis. Von Hand gelöst ist dagegen entschieden.
     */
    private static boolean ohneRechnungsposition(Ergebnis e) {
        return e.stand() != Stand.KEINE && e.moeglicheRechnungspositionen().isEmpty()
                && e.positionen().stream().noneMatch(LieferbelegPosition::istRechnung);
    }

    /**
     * Nach erneutem Auslesen kann in einer aufgeteilten Rechnung eine Position ohne Ziel stehen. Das Zeugnis dazu ist
     * bei allen Projekten dieser Rechnung offen, aus demselben Grund wie {@link #ohneRechnungsposition}.
     */
    private static boolean betrifftPositionOhneZiel(Ergebnis e, ProjektPositionen eigene) {
        return Stream.concat(e.positionen().stream(), e.stand() == Stand.VORSCHLAG
                ? e.moeglicheRechnungspositionen().stream() : Stream.empty())
                .anyMatch(p -> eigene.ohneZiel().contains(p.id()));
    }

    private static boolean trifft(List<LieferbelegPosition> positionen, ProjektPositionen eigene) {
        return positionen.stream().anyMatch(p -> eigene.mengen().containsKey(p.id()));
    }

    /** Belegdatum, ohne eines der Tag des Hochladens. */
    static LocalDate datum(LieferantDokument d) {
        if (d.getGeschaeftsdaten() != null && d.getGeschaeftsdaten().getDokumentDatum() != null) {
            return d.getGeschaeftsdaten().getDokumentDatum();
        }
        return d.getUploadDatum() == null ? null : d.getUploadDatum().toLocalDate();
    }

    /**
     * @param nachPositionen Rechnungen, die nach Positionen aufgeteilt sind
     * @param mengen         Warenpositionen, die (auch) auf dieses Projekt gehen, mit seinem Anteil
     * @param ohneZiel       Warenpositionen dieser Rechnungen, die noch zu keinem Projekt und keiner Kostenstelle gehören
     */
    private record ProjektPositionen(Set<Long> nachPositionen, Map<Long, BigDecimal> mengen, Set<Long> ohneZiel) {
    }

    private ProjektPositionen eigenePositionen(Long projektId, List<Long> rechnungen) {
        List<LieferantDokumentPosition> alle = InBloecken.lade(rechnungen, positionen::findeMitZielen);
        Set<Long> nachPositionen = alle.stream().filter(LieferantDokumentPosition::istZugeordnet)
                .map(p -> p.getGeschaeftsdokument().getId()).collect(Collectors.toSet());
        Map<Long, BigDecimal> mengen = new HashMap<>();
        Set<Long> ohneZiel = new HashSet<>();
        for (LieferantDokumentPosition p : alle) {
            if (p.getPositionsArt() != PositionsArt.WARE) {
                continue;
            }
            if (!nachPositionen.contains(p.getGeschaeftsdokument().getId())) {
                mengen.put(p.getId(), p.getMenge());
            } else if (!p.istZugeordnet()) {
                ohneZiel.add(p.getId());
            } else {
                p.anteilFuerProjekt(projektId).ifPresent(a -> mengen.put(p.getId(), a.menge()));
            }
        }
        return new ProjektPositionen(nachPositionen, mengen, ohneZiel);
    }

    /** Lagerware und Reststücke; was schon über eine Rechnung da ist, erscheint nicht doppelt. */
    private List<Eintrag> vonHand(Long projektId, List<Eintrag> automatisch) {
        Set<Long> schonDa = automatisch.stream().map(e -> e.teil().getId()).collect(Collectors.toSet());
        List<ZeugnisProjekt> verknuepft = hinzugefuegte.findeZuProjekt(projektId).stream()
                .filter(v -> !schonDa.contains(v.getTeil().getId())).toList();
        if (verknuepft.isEmpty()) {
            return List.of();
        }
        Set<Long> dokumentIds = verknuepft.stream().map(v -> v.getTeil().getAufteilung().getDokumentId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Auswertung auswertung = zuordnungen.zuZeugnissen(dokumentIds);
        Map<Long, List<ZeugnisZeile>> jeTeil = zeilenJeTeil(dokumentIds);
        return verknuepft.stream().map(v -> eintrag(v.getTeil(), jeTeil, auswertung, v)).toList();
    }

    private static Eintrag eintrag(ZeugnisTeil teil, Map<Long, List<ZeugnisZeile>> jeTeil, Auswertung auswertung,
            ZeugnisProjekt vonHand) {
        Long dokumentId = teil.getAufteilung().getDokumentId();
        List<ZeugnisZeile> eigene = jeTeil.getOrDefault(teil.getId(), List.of());
        var belege = auswertung.belege().get(dokumentId);
        return new Eintrag(teil, eigene,
                auswertung.beleg(dokumentId, eigene, LieferantDokumentTyp.LIEFERSCHEIN, belege.lieferscheine()),
                auswertung.beleg(dokumentId, eigene, LieferantDokumentTyp.RECHNUNG, belege.rechnungen()), vonHand);
    }

    /** Teile ohne Bezug zu einem Projekt, für die Suche; in der Reihenfolge von {@code teilIds}. */
    List<Eintrag> eintraege(List<Long> teilIds) {
        if (teilIds.isEmpty()) {
            return List.of();
        }
        Map<Long, ZeugnisTeil> geladen = teile.findeMitDokument(teilIds).stream()
                .collect(Collectors.toMap(ZeugnisTeil::getId, t -> t));
        Set<Long> dokumentIds = geladen.values().stream().map(t -> t.getAufteilung().getDokumentId())
                .collect(Collectors.toSet());
        Auswertung auswertung = zuordnungen.zuZeugnissen(dokumentIds);
        Map<Long, List<ZeugnisZeile>> jeTeil = zeilenJeTeil(dokumentIds);
        return teilIds.stream().map(geladen::get).map(t -> eintrag(t, jeTeil, auswertung, null)).toList();
    }
}
