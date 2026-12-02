package org.example.kalkulationsprogramm.service.zeitbericht;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.UrlaubstageRechner;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Abwesend;
import org.example.kalkulationsprogramm.service.zeitbericht.MitarbeiterBerichtDaten.Tag;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.example.kalkulationsprogramm.service.zeitbericht.BerichtStunden.hundertstel;

/**
 * Lädt die Tageszeilen eines Mitarbeiter-Berichts: Soll und Feiertagsgutschrift aus dem {@link TagesSollService}
 * (derselbe Rechenweg wie im Kalender), Arbeit als Summe von {@code anzahl_in_stunden} je Buchung ohne Pausen
 * (dieselbe Zahl wie im Stundenkonto) und alle Abwesenheiten des Tages. Urlaubstage zählt der
 * {@link UrlaubstageRechner} wie das Urlaubskonto (halber Tag 0,5).
 */
@Component
@RequiredArgsConstructor
public class MitarbeiterBerichtTage {

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final AbwesenheitRepository abwesenheitRepository;
    private final TagesSollService tagesSollService;
    private final UrlaubstageRechner urlaubstageRechner;

    public List<Tag> tage(Mitarbeiter mitarbeiter, LocalDate von, LocalDate bis, Map<LocalDate, String> feiertage) {
        Long id = mitarbeiter.getId();
        Map<LocalDate, BigDecimal> soll = tagesSollService.periodenSollJeTag(id, von, bis);
        Map<LocalDate, BigDecimal> gutschrift = tagesSollService.feiertagsGutschriftJeTag(id, von, bis);
        Map<LocalDate, BigDecimal> arbeit = arbeitJeTag(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(
                id, von.atStartOfDay(), bis.plusDays(1).atStartOfDay().minusNanos(1)));
        Map<LocalDate, List<Abwesend>> abwesend = abwesenheitenJeTag(mitarbeiter,
                abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(id, von, bis), soll);

        List<Tag> tage = new ArrayList<>();
        for (LocalDate datum = von; !datum.isAfter(bis); datum = datum.plusDays(1)) {
            tage.add(new Tag(datum, hundertstel(soll.get(datum)), hundertstel(arbeit.get(datum)),
                    abwesend.getOrDefault(datum, List.of()), feiertage.get(datum), hundertstel(gutschrift.get(datum))));
        }
        return tage;
    }

    /** Urlaubstage vom 1. Januar des Jahres bis zum Vortag von {@code von} (0, wenn der Zeitraum dort beginnt). */
    public BigDecimal urlaubstageVorher(Mitarbeiter mitarbeiter, int jahr, LocalDate von) {
        LocalDate jahresbeginn = LocalDate.of(jahr, 1, 1);
        if (!von.isAfter(jahresbeginn)) {
            return BigDecimal.ZERO;
        }
        return urlaubstageRechner.urlaubstage(
                abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(mitarbeiter.getId(), jahresbeginn,
                        von.minusDays(1)),
                UrlaubstageRechner.sollLader(mitarbeiter, tagesSollService));
    }

    /** Wie {@code MonatsSaldoService}: Pausen und offene Buchungen (ohne Stunden) zählen nicht. */
    private static Map<LocalDate, BigDecimal> arbeitJeTag(List<Zeitbuchung> buchungen) {
        Map<LocalDate, BigDecimal> jeTag = new HashMap<>();
        for (Zeitbuchung b : buchungen) {
            if (b.getTyp() == BuchungsTyp.PAUSE || b.getStartZeit() == null || b.getAnzahlInStunden() == null) {
                continue;
            }
            jeTag.merge(b.getStartZeit().toLocalDate(), hundertstel(b.getAnzahlInStunden()), BigDecimal::add);
        }
        return jeTag;
    }

    private Map<LocalDate, List<Abwesend>> abwesenheitenJeTag(Mitarbeiter mitarbeiter, List<Abwesenheit> liste,
            Map<LocalDate, BigDecimal> sollJeTag) {
        List<Abwesenheit> mitDatum = liste.stream().filter(a -> a.getDatum() != null).toList();
        Map<LocalDate, BigDecimal> sollFuerUrlaub = urlaubstageRechner.sollFuerUrlaub(mitDatum,
                UrlaubstageRechner.sollLader(mitarbeiter, tagesSollService));
        return mitDatum.stream().collect(Collectors.groupingBy(Abwesenheit::getDatum, Collectors.collectingAndThen(
                Collectors.mapping(a -> abwesend(a, sollFuerUrlaub, sollJeTag), Collectors.toList()),
                l -> l.stream().sorted(Comparator.comparing(Abwesend::art)).toList())));
    }

    /**
     * Tagesanteil: Urlaub mit dem Soll des Urlaubskontos (Arbeitssoll), damit Bericht und Urlaubskonto dieselbe Zahl
     * zeigen; die übrigen Arten nach derselben Regel mit dem Tagessoll der Tagesliste.
     */
    private Abwesend abwesend(Abwesenheit a, Map<LocalDate, BigDecimal> sollFuerUrlaub,
            Map<LocalDate, BigDecimal> sollJeTag) {
        Abwesenheitsart art = Abwesenheitsart.aus(a.getTyp());
        BigDecimal soll = art == Abwesenheitsart.URLAUB ? sollFuerUrlaub.get(a.getDatum()) : sollJeTag.get(a.getDatum());
        return new Abwesend(art, hundertstel(a.getStunden()), urlaubstageRechner.anteil(a, soll));
    }
}
