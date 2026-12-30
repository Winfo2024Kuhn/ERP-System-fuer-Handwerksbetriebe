package org.example.kalkulationsprogramm.service.wareneingang;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangKontrolle;
import org.example.kalkulationsprogramm.domain.WareneingangPosition;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.offeneposten.ZurueckgestelltDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentPositionRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.service.wareneingang.Belegnetz.Lieferungen;
import org.example.kalkulationsprogramm.service.wareneingang.Rechnungsreihe.Anspruch;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Aeltere;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Lieferung;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Vorgang;
import org.example.kalkulationsprogramm.service.wareneingang.Zurueckstellung.Zeile;
import org.springframework.stereotype.Component;

/**
 * Welche Eingangsrechnungen sind zurückgestellt, weil Ware fehlt oder reklamiert ist? Einzige Stelle dafür: Offene
 * Posten, Sammelüberweisung, gesammeltes „Bezahlt“ und der Nachweis im Wareneingang fragen alle hier. Lädt für die
 * ganze Liste auf einmal; die Regeln stehen in {@link Zurueckstellung}. Gespeichert wird nichts.
 */
@Component
@RequiredArgsConstructor
public class RechnungsRueckstellung {

    private final WareneingangEinstellung einstellung;
    private final BelegnetzLader lader;
    private final WareneingangKontrolleRepository kontrollen;
    private final LieferantDokumentPositionRepository positionen;

    /**
     * @param grund            {@code null} = nicht zurückgestellt
     * @param freiNachKlaerung zurückgestellt, aber nur wegen der einen Reklamation
     */
    record Ausblick(ZurueckgestelltDto grund, boolean freiNachKlaerung) {
    }

    /**
     * Nur zurückgestellte Rechnungen stehen in der Antwort, nach ID. Bezahlte, Gutschriften und alles bei
     * ausgeschalteter Kontrolle fehlen immer. In der Transaktion des Aufrufers, falls das Dokument noch nicht geladen
     * ist.
     */
    public Map<Long, ZurueckgestelltDto> fuer(Collection<LieferantGeschaeftsdokument> rechnungen) {
        Map<Long, ZurueckgestelltDto> ergebnis = new HashMap<>();
        lade(rechnungen).forEach((id, vorgang) -> Zurueckstellung.pruefe(vorgang)
                .ifPresent(grund -> ergebnis.put(id, grund)));
        return ergebnis;
    }

    /** Dieselbe Prüfung und dazu: Was wäre, wenn die Reklamation dieser Lieferung geschlossen wäre? */
    Map<Long, Ausblick> ausblick(Collection<LieferantGeschaeftsdokument> rechnungen, Long lieferungId) {
        Map<Long, Ausblick> ergebnis = new HashMap<>();
        lade(rechnungen).forEach((id, vorgang) -> {
            Optional<ZurueckgestelltDto> grund = Zurueckstellung.pruefe(vorgang);
            ergebnis.put(id, new Ausblick(grund.orElse(null), grund.isPresent()
                    && Zurueckstellung.pruefe(vorgang.ohneReklamation(lieferungId)).isEmpty()));
        });
        return ergebnis;
    }

    private Map<Long, Vorgang> lade(Collection<LieferantGeschaeftsdokument> rechnungen) {
        List<Long> ids = rechnungen.stream().filter(RechnungsRueckstellung::kommtInFrage)
                .map(LieferantGeschaeftsdokument::getId).toList();
        if (ids.isEmpty() || !einstellung.istErweitert()) {
            return Map.of();
        }
        Belegnetz netz = lader.zuRechnungen(ids);
        Map<Long, Fall> faelle = new LinkedHashMap<>();
        ids.forEach(id -> faelle.put(id, Fall.aus(netz, id)));
        Map<Long, WareneingangKontrolle> kontrolliert = InBloecken.lade(
                faelle.values().stream().flatMap(f -> f.lieferungen().stream()).toList(), kontrollen::findeMitPositionen)
                .stream().collect(Collectors.toMap(k -> k.getLieferschein().getId(), Function.identity(),
                        (a, b) -> a));
        // Ohne eine einzige Kontrolle gibt es keinen Hinweis; dann braucht es auch keine Positionen.
        faelle.values().removeIf(f -> f.lieferungen().stream().noneMatch(kontrolliert::containsKey));
        Set<Long> gebraucht = new HashSet<>(faelle.keySet());
        faelle.values().forEach(f -> {
            f.aeltere().forEach(a -> gebraucht.add(a.rechnungId()));
            f.bestellung().ifPresent(gebraucht::add);
            f.lieferungen().stream().filter(l -> !kontrolliert.containsKey(l)).forEach(gebraucht::add);
        });
        Map<Long, List<GespeichertePosition>> zeilen = InBloecken.lade(gebraucht, positionen::findeFuerVergleich)
                .stream().collect(Collectors.groupingBy(GespeichertePosition::geschaeftsdokumentId));
        Function<Collection<Long>, List<Lieferung>> alsLieferungen = l -> l.stream()
                .map(id -> lieferung(netz, id, kontrolliert.get(id), zeilen)).toList();
        Map<Long, Vorgang> ergebnis = new LinkedHashMap<>();
        faelle.forEach((id, f) -> ergebnis.put(id, new Vorgang(zeilen.getOrDefault(id, List.of()),
                f.gehoeren().direkt(), alsLieferungen.apply(f.gehoeren().ids()), alsLieferungen.apply(f.weitere()),
                f.ware(), f.aeltere().stream().map(a -> new Aeltere(zeilen.getOrDefault(a.rechnungId(), List.of()),
                        a.lieferungen())).toList(),
                f.bestellung().map(ab -> zeilen.getOrDefault(ab, List.of())).orElse(null),
                f.gutgeschrieben())));
        return ergebnis;
    }

    /**
     * Was das Belegnetz zu einer Rechnung sagt.
     *
     * @param gehoeren       Lieferungen der Rechnung, deren Reklamation sie aufhält
     * @param weitere        die übrigen, auf die sie oder eine ältere zugreift, auch andere Exemplare
     * @param bestellung     die geltende Auftragsbestätigung, nur mit älteren Rechnungen wichtig
     * @param gutgeschrieben zu dieser Rechnung gibt es eine Gutschrift
     */
    private record Fall(Lieferungen gehoeren, Set<Long> weitere, List<String> ware, List<Anspruch> aeltere,
                        Optional<Long> bestellung, boolean gutgeschrieben) {

        static Fall aus(Belegnetz netz, Long rechnungId) {
            Lieferungen gehoeren = netz.lieferungenZu(rechnungId);
            Rechnungsreihe reihe = new Rechnungsreihe(netz, rechnungId);
            List<Anspruch> aeltere = reihe.frueherer();
            Set<Long> weitere = reihe.dokumente(Stream.concat(Stream.of(reihe.eigener()), aeltere.stream()).toList());
            weitere.removeAll(gehoeren.ids());
            return new Fall(gehoeren, weitere, reihe.eigener().lieferungen(), aeltere,
                    netz.geltendeBestellung(rechnungId), reihe.selbstGutgeschrieben());
        }

        List<Long> lieferungen() {
            return Stream.concat(gehoeren.ids().stream(), weitere.stream()).toList();
        }
    }

    private static boolean kommtInFrage(LieferantGeschaeftsdokument gd) {
        return !Boolean.TRUE.equals(gd.getBezahlt()) && gd.getDokument() != null
                && gd.getDokument().getTyp() == LieferantDokumentTyp.RECHNUNG;
    }

    private static Lieferung lieferung(Belegnetz netz, Long id, WareneingangKontrolle kontrolle,
                                       Map<Long, List<GespeichertePosition>> zeilen) {
        String nummer = netz.knoten(id).nummer();
        if (kontrolle == null) {
            return new Lieferung(id, nummer, false, false, zeilen.getOrDefault(id, List.of()).stream()
                    .filter(z -> z.positionsArt() == PositionsArt.WARE).map(z -> new Zeile(z, null, false)).toList());
        }
        List<WareneingangPosition> offen = kontrolle.offeneMaengel();
        return new Lieferung(id, nummer, true, kontrolle.hatOffeneReklamation(), kontrolle.getPositionen().stream()
                .map(p -> new Zeile(alsWare(p), p.getMangel(), offen.contains(p))).toList());
    }

    /** Eine kontrollierte Position, wie sie {@link ArtikelZuordnung} versteht: Es zählt, was angekommen ist. */
    static GespeichertePosition alsWare(WareneingangPosition p) {
        return new GespeichertePosition(p.getId(), null, PositionsArt.WARE, p.getArtikelnummer(), p.getBezeichnung(),
                p.getAngekommen(), p.getEinheit(), p.getWerkstoff(), p.getCharge(), p.getAbmessung());
    }
}
