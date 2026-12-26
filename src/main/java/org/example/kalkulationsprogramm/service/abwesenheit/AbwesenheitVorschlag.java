package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository.Zeitraum;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Die eine Regel, für welchen Urlaub das Programm eine Abwesenheit vorschlägt (Glocke und „Meine Anträge“): genehmigter
 * Urlaub, der noch nicht vorbei ist und nicht gerade zurückgezogen werden soll, das eigene Postfach antwortet automatisch, und keine eigene Notiz überschneidet den
 * Zeitraum. Auch eine ausgeschaltete zählt: Dann hat der Benutzer sich schon entschieden.
 */
@Component
@RequiredArgsConstructor
public class AbwesenheitVorschlag {

    private final OutOfOfficeScheduleRepository notizen;
    private final Clock clock;

    /** IDs der Anträge, zu denen eine Abwesenheit vorgeschlagen wird – eine Abfrage für alle. */
    public Set<Long> antragIds(FrontendUserProfile benutzer, Collection<Urlaubsantrag> antraege) {
        LocalDate heute = AbwesenheitAnzeige.heute(clock);
        List<Urlaubsantrag> moegliche = antraege.stream()
                .filter(a -> a.getTyp() == Urlaubsantrag.Typ.URLAUB && a.getStatus() == Urlaubsantrag.Status.GENEHMIGT
                        && a.getRueckzugBeantragtAm() == null
                        && !a.getBisDatum().isBefore(heute))
                .toList();
        if (moegliche.isEmpty() || AbwesenheitPostfach.hinweis(benutzer.getEmailAbsender()) != null) {
            return Set.of();
        }
        LocalDate von = moegliche.stream().map(Urlaubsantrag::getVonDatum).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate bis = moegliche.stream().map(Urlaubsantrag::getBisDatum).max(Comparator.naturalOrder()).orElseThrow();
        List<Zeitraum> eingestellt = notizen.findZeitraeume(benutzer.getId(), von, bis);
        return moegliche.stream()
                .filter(a -> eingestellt.stream().noneMatch(z -> ueberschneidet(z, a)))
                .map(Urlaubsantrag::getId).collect(Collectors.toSet());
    }

    /** Zu welchen dieser Anträge noch eine eigene Notiz eingeschaltet ist, die läuft oder erst kommt. */
    public Set<Long> mitEingeschalteterNotiz(FrontendUserProfile benutzer, Collection<Urlaubsantrag> antraege) {
        if (antraege.isEmpty()) {
            return Set.of();
        }
        List<Zeitraum> aktiv = notizen.findAktiveZeitraeume(List.of(benutzer.getId()), AbwesenheitAnzeige.heute(clock));
        return antraege.stream().filter(a -> aktiv.stream().anyMatch(z -> ueberschneidet(z, a)))
                .map(Urlaubsantrag::getId).collect(Collectors.toSet());
    }

    private static boolean ueberschneidet(Zeitraum z, Urlaubsantrag a) {
        return !z.von().isAfter(a.getBisDatum()) && !z.bis().isBefore(a.getVonDatum());
    }
}
