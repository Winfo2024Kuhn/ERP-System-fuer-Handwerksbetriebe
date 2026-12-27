package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.KrankheitVorschlagDto;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository.Krankheitstag;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoVersionRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Wer ist seit mindestens vier Wochen am Stück krank, ohne dass eine lange Krankheit eingetragen ist? Für die Seite
 * „Lange Krankheit“ und die Glocke der Admins. Tage ohne Arbeit (Wochenende, Feiertag, freier Tag) unterbrechen nicht;
 * jeder andere Tag ohne Krankheit schon. Nur die letzten Tage bis heute dürfen fehlen, denn die trägt das Büro oft erst
 * später ein: höchstens {@value #OFFEN_BIS_TAGE}, und nur solange dort weder gestempelt noch etwas anderes eingetragen ist.
 */
@Component
@RequiredArgsConstructor
public class KrankheitVorschlaege {

    static final int AB_TAGEN = 28;
    /** Mehr freie Tage am Stück gibt es nicht; größere Lücken zwischen zwei Krankheitstagen beenden die Suche sofort. */
    private static final int GROESSTE_LUECKE = 21;
    /** So viele Kalendertage bis heute dürfen noch ohne Eintrag sein. */
    static final int OFFEN_BIS_TAGE = 7;

    private final AbwesenheitRepository abwesenheiten;
    private final LangzeitkrankmeldungRepository meldungen;
    private final ZeitbuchungRepository zeitbuchungen;
    private final ZeitkontoVersionRepository arbeitszeiten;
    private final FeiertagService feiertagService;
    private final Clock clock;

    /**
     * Längste Krankheit zuerst. Die Glocke fragt jede Minute: Meist bleibt es bei einer Abfrage, mit Verdachtsfällen
     * sind es wenige mehr, egal für wie viele Mitarbeiter.
     */
    @Transactional(readOnly = true)
    public List<KrankheitVorschlagDto> liste() {
        LocalDate heute = LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
        List<Verdacht> lange = abwesenheiten
                .findKrankheitstageOhneLaufendeMeldung(heute.minusYears(2), heute.minusDays(OFFEN_BIS_TAGE), heute).stream()
                .collect(Collectors.groupingBy(Krankheitstag::getMitarbeiterId)).values().stream()
                .map(Verdacht::aus).filter(Verdacht::langGenug).toList();
        if (lange.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = lange.stream().map(Verdacht::mitarbeiterId).collect(Collectors.toSet());
        LocalDate von = lange.stream().map(Verdacht::fruehestens).min(LocalDate::compareTo).orElseThrow();
        Set<Long> wiederDa = wiederDa(lange, ids, heute);
        Map<Long, LocalDate> letzteMeldungBis = meldungen.findUeberlappendeVonMitarbeitern(ids, von, heute).stream()
                .collect(Collectors.toMap(m -> m.getMitarbeiter().getId(), Langzeitkrankmeldung::getEnde, (a, b) -> a.isAfter(b) ? a : b));
        Map<Long, List<ZeitkontoVersion>> versionen = arbeitszeiten.findVonMitarbeiternImZeitraum(ids, von, heute).stream()
                .collect(Collectors.groupingBy(v -> v.getMitarbeiter().getId()));
        Set<LocalDate> feiertage = feiertagService.getFeiertageZwischen(von, heute).stream().map(Feiertag::getDatum).collect(Collectors.toSet());

        List<KrankheitVorschlagDto> vorschlaege = new ArrayList<>();
        for (Verdacht v : lange) {
            if (wiederDa.contains(v.mitarbeiterId())) continue;
            // Was schon zu einer beendeten langen Krankheit gehört, zählt nicht noch einmal.
            LocalDate meldungBis = letzteMeldungBis.get(v.mitarbeiterId());
            LocalDate ab = meldungBis != null && !meldungBis.isBefore(v.fruehestens()) ? meldungBis.plusDays(1) : v.fruehestens();
            LocalDate beginn = beginn(v, ab, tag -> !feiertage.contains(tag)
                    && arbeitstag(versionen.getOrDefault(v.mitarbeiterId(), List.of()), tag));
            if (beginn != null && dauer(beginn, v.letzter()) >= AB_TAGEN) {
                vorschlaege.add(new KrankheitVorschlagDto(v.mitarbeiterId(), v.name(), beginn, dauer(beginn, heute)));
            }
        }
        vorschlaege.sort(Comparator.comparing(KrankheitVorschlagDto::beginn).thenComparing(KrankheitVorschlagDto::mitarbeiterId));
        return vorschlaege;
    }

    /** Wer nach seinem letzten Krankheitstag gestempelt hat oder etwas anderes eingetragen bekam. */
    private Set<Long> wiederDa(List<Verdacht> lange, Set<Long> ids, LocalDate heute) {
        Map<Long, LocalDate> letzter = lange.stream().collect(Collectors.toMap(Verdacht::mitarbeiterId, Verdacht::letzter));
        LocalDate ab = heute.minusDays(OFFEN_BIS_TAGE);
        Set<Long> wiederDa = new HashSet<>();
        zeitbuchungen.findLetzteBuchungen(ids, ab.atStartOfDay(), heute.plusDays(1).atStartOfDay()).stream()
                .filter(b -> b.getStart().toLocalDate().isAfter(letzter.get(b.getMitarbeiterId())))
                .forEach(b -> wiederDa.add(b.getMitarbeiterId()));
        abwesenheiten.findByMitarbeiterIdInAndDatumBetween(ids, ab, heute).stream()
                .filter(a -> a.getDatum().isAfter(letzter.get(a.getMitarbeiter().getId())))
                .forEach(a -> wiederDa.add(a.getMitarbeiter().getId()));
        return wiederDa;
    }

    /** Erster Tag der ununterbrochenen Krankheit bis zum letzten Krankheitstag, nicht vor {@code ab}; {@code null} = keiner. */
    private static LocalDate beginn(Verdacht v, LocalDate ab, Predicate<LocalDate> arbeitstag) {
        LocalDate beginn = null;
        for (LocalDate tag = v.letzter(); !tag.isBefore(ab); tag = tag.minusDays(1)) {
            if (v.krank().contains(tag)) {
                beginn = tag;
            } else if (arbeitstag.test(tag)) {
                break;
            }
        }
        return beginn;
    }

    /** Ohne hinterlegte Arbeitszeit (z. B. Geschäftsführer) gilt Montag bis Freitag. */
    private static boolean arbeitstag(List<ZeitkontoVersion> versionen, LocalDate tag) {
        return versionen.stream().filter(v -> !v.getGueltigVon().isAfter(tag) && (v.getGueltigBis() == null || !v.getGueltigBis().isBefore(tag)))
                .findFirst().map(v -> v.getSollstundenFuerTag(tag.getDayOfWeek().getValue()).signum() > 0)
                .orElseGet(() -> WerktageRechner.istMontagBisFreitag(tag));
    }

    /** Krankheitstage eines Mitarbeiters; {@code fruehestens} ist nur grob, ohne Arbeitszeit und Feiertage gerechnet. */
    private record Verdacht(Long mitarbeiterId, String name, Set<LocalDate> krank, LocalDate fruehestens, LocalDate letzter) {

        static Verdacht aus(List<Krankheitstag> aufsteigend) {
            Krankheitstag letzter = aufsteigend.getLast();
            LocalDate fruehestens = letzter.getDatum();
            for (Krankheitstag tag : aufsteigend.reversed()) {
                if (ChronoUnit.DAYS.between(tag.getDatum(), fruehestens) > GROESSTE_LUECKE) break;
                fruehestens = tag.getDatum();
            }
            return new Verdacht(letzter.getMitarbeiterId(), letzter.getVorname() + " " + letzter.getNachname(),
                    aufsteigend.stream().map(Krankheitstag::getDatum).collect(Collectors.toSet()), fruehestens, letzter.getDatum());
        }

        boolean langGenug() {
            return dauer(fruehestens, letzter) >= AB_TAGEN;
        }
    }

    private static int dauer(LocalDate beginn, LocalDate bis) {
        return (int) ChronoUnit.DAYS.between(beginn, bis) + 1;
    }
}
