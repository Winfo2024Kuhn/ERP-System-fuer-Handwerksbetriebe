package org.example.kalkulationsprogramm.service.erfolgsanalyse;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.dto.Projekt.FehlendeLohnabrechnungDto;
import org.example.kalkulationsprogramm.repository.LohnpflichtigePerson;
import org.example.kalkulationsprogramm.repository.MitarbeiterMonat;

/**
 * Regel „welche Lohnabrechnung fehlt“ – rein, ohne Datenbank, damit sie für sich testbar ist.
 *
 * <p>Für einen lohnpflichtigen Mitarbeiter fehlt in einem Monat die Abrechnung, wenn der Monat
 * vorbei ist, der Mitarbeiter zu Monatsende schon eingetreten war, es keine Abrechnung mit
 * Bruttolohn gibt und niemand „Kein Lohn in diesem Monat“ vermerkt hat.</p>
 *
 * <p>Ein vergangenes Jahr ganz ohne Abrechnung mit Bruttolohn meldet nur den Hinweis
 * {@code keineLohnabrechnungenImJahr} statt zwölf Lücken je Mitarbeiter: dann wurden die
 * Abrechnungen dieses Jahres nie eingelesen, und eine lange Liste hilft niemandem.</p>
 */
public final class FehlendeLohnabrechnungen {

    private static final Comparator<FehlendeLohnabrechnungDto> REIHENFOLGE =
            Comparator.comparingInt(FehlendeLohnabrechnungDto::monat)
                    .thenComparing(FehlendeLohnabrechnungDto::mitarbeiterName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(FehlendeLohnabrechnungDto::mitarbeiterId);

    private FehlendeLohnabrechnungen() {
    }

    /** Ergebnis der Prüfung eines Jahres. */
    public record Ergebnis(List<FehlendeLohnabrechnungDto> fehlend, boolean keineLohnabrechnungenImJahr) {
    }

    /**
     * @param bisMonat  Monatsfilter der Erfolgsanalyse; geprüft wird Januar bis dahin, ohne Filter das ganze Jahr
     * @param heute     aktueller Monat; er selbst und alles danach gilt nie als fehlend
     * @param mitBrutto Monate mit Abrechnung mit Bruttolohn im Jahr, von allen Mitarbeitern
     * @param keinLohn  Monate mit Vermerk „Kein Lohn in diesem Monat“ im Jahr
     */
    public static Ergebnis pruefe(int jahr, Integer bisMonat, YearMonth heute, List<LohnpflichtigePerson> personen,
            Collection<MitarbeiterMonat> mitBrutto, Collection<MitarbeiterMonat> keinLohn) {
        if (jahr < heute.getYear() && mitBrutto.isEmpty()) {
            return new Ergebnis(List.of(), true);
        }
        Set<MitarbeiterMonat> erledigt = new HashSet<>(mitBrutto);
        erledigt.addAll(keinLohn);
        int letzterMonat = bisMonat == null ? 12 : bisMonat;
        List<FehlendeLohnabrechnungDto> fehlend = new ArrayList<>();
        for (LohnpflichtigePerson person : personen) {
            String name = name(person);
            for (int monat = 1; monat <= letzterMonat; monat++) {
                YearMonth ym = YearMonth.of(jahr, monat);
                if (!ym.isBefore(heute) || nochNichtEingetreten(person, ym)
                        || erledigt.contains(new MitarbeiterMonat(person.id(), monat))) {
                    continue;
                }
                fehlend.add(new FehlendeLohnabrechnungDto(person.id(), name, jahr, monat));
            }
        }
        fehlend.sort(REIHENFOLGE);
        return new Ergebnis(List.copyOf(fehlend), false);
    }

    private static boolean nochNichtEingetreten(LohnpflichtigePerson person, YearMonth monat) {
        LocalDate eintritt = person.eintrittsdatum();
        return eintritt != null && eintritt.isAfter(monat.atEndOfMonth());
    }

    private static String name(LohnpflichtigePerson person) {
        return Stream.of(person.vorname(), person.nachname())
                .filter(teil -> teil != null && !teil.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
    }
}
