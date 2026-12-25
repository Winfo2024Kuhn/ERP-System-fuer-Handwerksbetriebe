package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.KostenstellenHaeufigkeit;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.service.BelegVorschlagService;
import org.example.kalkulationsprogramm.service.BelegVorschlagService.Quelle;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Schlägt für einen Beleg eine Kostenstelle vor und speichert nie selbst. Reihenfolge: Vorschlag der KI, Kostenstelle
 * aus dem Lieferanten, häufigste Zuordnung der letzten zwei Jahre bei diesem Lieferanten. Nur aktive Kostenstellen.
 *
 * <p>Für beliebig viele Belege bleiben es höchstens vier Abfragen.
 */
@Service
@RequiredArgsConstructor
public class KostenstellenVorschlag {

    private static final int HISTORIE_JAHRE = 2;

    private final KostenstelleRepository kostenstellen;
    private final BelegRepository belege;
    private final BelegKostenstellenAnteilRepository belegAnteile;
    private final LieferantDokumentProjektAnteilRepository dokumentAnteile;

    /** @return Vorschlag oder {@code null} */
    public BelegDto.VorschlagDto fuer(Beleg beleg) {
        return fuer(List.of(beleg)).get(beleg.getId());
    }

    /** @return Vorschlag je Beleg-ID; Belege ohne Vorschlag fehlen */
    public Map<Long, BelegDto.VorschlagDto> fuer(Collection<Beleg> auswahl) {
        Map<Long, Kostenstelle> vonDerKi = aktiveVonDerKi(auswahl);
        Map<Long, BelegDto.VorschlagDto> ergebnis = new HashMap<>();
        for (Beleg beleg : auswahl) {
            Kostenstelle ki = beleg.getKiVorgeschlagenerKostenstelleId() == null ? null
                    : vonDerKi.get(beleg.getKiVorgeschlagenerKostenstelleId());
            Kostenstelle standard = beleg.getLieferant() == null ? null
                    : beleg.getLieferant().getStandardKostenstelle();
            if (ki != null) {
                ergebnis.put(beleg.getId(), vorschlag(ki.getId(), ki.getBezeichnung(), Quelle.KI,
                        BelegVorschlagService.kiBegruendung(beleg)));
            } else if (standard != null && standard.isAktiv()) {
                ergebnis.put(beleg.getId(), vorschlag(standard.getId(), standard.getBezeichnung(),
                        Quelle.LIEFERANT_STANDARD, "Diese Kostenstelle ist bei "
                                + beleg.getLieferant().getLieferantenname() + " hinterlegt."));
            }
        }
        ergaenzeAusHistorie(auswahl, ergebnis);
        return ergebnis;
    }

    private Map<Long, Kostenstelle> aktiveVonDerKi(Collection<Beleg> auswahl) {
        Set<Long> ids = auswahl.stream().map(Beleg::getKiVorgeschlagenerKostenstelleId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of() : kostenstellen.findAllById(ids).stream().filter(Kostenstelle::isAktiv)
                .collect(Collectors.toMap(Kostenstelle::getId, Function.identity()));
    }

    private void ergaenzeAusHistorie(Collection<Beleg> auswahl, Map<Long, BelegDto.VorschlagDto> ergebnis) {
        List<Beleg> offen = auswahl.stream()
                .filter(b -> b.getLieferant() != null && !ergebnis.containsKey(b.getId())).toList();
        if (offen.isEmpty()) {
            return;
        }
        Set<Long> lieferanten = offen.stream().map(b -> b.getLieferant().getId()).collect(Collectors.toSet());
        Map<Long, KostenstellenHaeufigkeit> haeufigste = haeufigsteJeLieferant(lieferanten);
        for (Beleg beleg : offen) {
            Lieferanten lieferant = beleg.getLieferant();
            KostenstellenHaeufigkeit treffer = haeufigste.get(lieferant.getId());
            if (treffer != null) {
                ergebnis.put(beleg.getId(), vorschlag(treffer.kostenstelleId(), treffer.bezeichnung(), Quelle.HISTORIE,
                        "Bei " + lieferant.getLieferantenname() + " hast du zuletzt " + treffer.anzahl()
                                + "-mal diese Kostenstelle genommen."));
            }
        }
    }

    /** Zuordnungen stehen am Lieferanten-Dokument, ältere noch am Beleg. Bei Gleichstand gewinnt die jüngere. */
    private Map<Long, KostenstellenHaeufigkeit> haeufigsteJeLieferant(Set<Long> lieferanten) {
        LocalDate ab = LocalDate.now().minusYears(HISTORIE_JAHRE);
        Comparator<KostenstellenHaeufigkeit> besser = Comparator.comparing(KostenstellenHaeufigkeit::anzahl)
                .thenComparing(KostenstellenHaeufigkeit::zuletzt);
        return Stream.of(dokumentAnteile.zaehleKostenstellenJeLieferant(lieferanten, ab),
                        belege.zaehleKostenstellenJeLieferant(lieferanten, ab),
                        belegAnteile.zaehleKostenstellenJeLieferant(lieferanten, ab))
                .flatMap(List::stream)
                .collect(Collectors.toMap(h -> List.of(h.lieferantId(), h.kostenstelleId()), Function.identity(),
                        KostenstellenVorschlag::zusammen))
                .values().stream()
                .collect(Collectors.toMap(KostenstellenHaeufigkeit::lieferantId, Function.identity(),
                        (a, b) -> besser.compare(a, b) >= 0 ? a : b));
    }

    private static KostenstellenHaeufigkeit zusammen(KostenstellenHaeufigkeit a, KostenstellenHaeufigkeit b) {
        return new KostenstellenHaeufigkeit(a.lieferantId(), a.kostenstelleId(), a.bezeichnung(),
                a.anzahl() + b.anzahl(), a.zuletzt().isAfter(b.zuletzt()) ? a.zuletzt() : b.zuletzt());
    }

    private static BelegDto.VorschlagDto vorschlag(Long id, String bezeichnung, Quelle quelle, String begruendung) {
        return BelegDto.VorschlagDto.builder().id(id).bezeichnung(bezeichnung).quelle(quelle.name())
                .begruendung(begruendung).build();
    }
}
