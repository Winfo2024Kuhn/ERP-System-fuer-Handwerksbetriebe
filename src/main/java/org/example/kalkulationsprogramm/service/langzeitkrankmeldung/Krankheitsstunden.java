package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Wie viele Stunden ein Krankheitstag zählt: Krankheit füllt nur die Lücke zwischen Tagessoll und schon gearbeiteten
 * Stunden. Wer morgens arbeitet und dann zum Arzt geht, macht so weder Überstunden noch Minus. Gilt für von Hand
 * gebuchte und für automatische Krankheitstage.
 */
@Component
@RequiredArgsConstructor
public class Krankheitsstunden {

    private final ZeitbuchungRepository zeitbuchungRepository;
    private final TagesSollService tagesSollService;

    /**
     * Ein Arbeitstag mit offener Lücke.
     *
     * @param stunden    zu arbeitende Stunden (ohne Feiertag) minus {@code gearbeitet}, immer größer als 0
     * @param gearbeitet an diesem Tag gestempelte Stunden ohne Pausen
     */
    public record Luecke(BigDecimal stunden, BigDecimal gearbeitet) {
    }

    /**
     * Arbeitstage im Zeitraum, an denen noch Stunden bis zum Tagessoll fehlen. Am halben Feiertag (Heiligabend) ist
     * nur die andere Hälfte zu arbeiten, also zählt auch nur sie. Ganze Feiertage, freie Tage, Tage ohne Arbeitszeit und
     * voll gearbeitete Tage fehlen in der Antwort. Je Zeitraum feste Zahl an Abfragen.
     */
    public Map<LocalDate, Luecke> luecken(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        if (bis.isBefore(von)) {
            return Map.of();
        }
        Map<LocalDate, BigDecimal> gearbeitet = gearbeitetJeTag(mitarbeiterId, von, bis);
        Map<LocalDate, Luecke> luecken = new LinkedHashMap<>();
        tagesSollService.arbeitsSollJeTag(mitarbeiterId, von, bis).forEach((tag, soll) -> {
            BigDecimal schon = gearbeitet.getOrDefault(tag, BigDecimal.ZERO);
            BigDecimal stunden = bisZumSoll(soll, schon);
            if (stunden.signum() > 0) {
                luecken.put(tag, new Luecke(stunden, schon));
            }
        });
        return luecken;
    }

    /** An diesem Tag gestempelte Stunden ohne Pausen. */
    public BigDecimal gearbeitet(Long mitarbeiterId, LocalDate tag) {
        return gearbeitetJeTag(mitarbeiterId, tag, tag).getOrDefault(tag, BigDecimal.ZERO);
    }

    /** {@code soll} minus {@code gearbeitet}, nie unter 0. */
    public static BigDecimal bisZumSoll(BigDecimal soll, BigDecimal gearbeitet) {
        return soll.subtract(gearbeitet).max(BigDecimal.ZERO);
    }

    /** Notiz am Krankheitstag; wurde gearbeitet, steht der Abzug da, sonst {@code sonst}. */
    public static String notiz(BigDecimal gearbeitet, String sonst) {
        return gearbeitet.signum() > 0
                ? "Krankheit (abzgl. " + gearbeitet.stripTrailingZeros().toPlainString() + " h gearbeitet)" : sonst;
    }

    private Map<LocalDate, BigDecimal> gearbeitetJeTag(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        List<Zeitbuchung> buchungen = zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(mitarbeiterId,
                von.atStartOfDay(), bis.atTime(LocalTime.of(23, 59, 59)));
        return buchungen.stream()
                .filter(b -> b.getTyp() != BuchungsTyp.PAUSE && Objects.nonNull(b.getAnzahlInStunden()))
                .collect(Collectors.toMap(b -> b.getStartZeit().toLocalDate(), Zeitbuchung::getAnzahlInStunden, BigDecimal::add));
    }
}
