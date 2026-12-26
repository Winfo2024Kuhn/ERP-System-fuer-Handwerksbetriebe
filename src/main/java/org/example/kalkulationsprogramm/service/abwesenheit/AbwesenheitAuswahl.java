package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.repository.OutOfOfficeScheduleRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Welche Notiz eine eingehende Mail beantwortet. Vorrang: persönliche des Postfach-Besitzers, dann eine des Betriebs für
 * genau dieses Postfach, dann der Firmenurlaub für alle Postfächer, zuletzt alte Notizen ohne Postfach (nur wenn der
 * Betrieb gar kein Postfach hat). Innerhalb einer Stufe gilt die zuletzt beginnende.
 */
@Component
@RequiredArgsConstructor
public class AbwesenheitAuswahl {

    private static final Limit EINE = Limit.of(1);

    private final OutOfOfficeScheduleRepository notizen;
    private final Clock clock;

    /**
     * @param postfach Postfach der Mail; leer = Standard-Konto eines Betriebs ohne Postfach
     * @param tag      Tag (Europe/Berlin), an dem die Mail abgeschickt wurde
     */
    public Optional<OutOfOfficeSchedule> finde(Optional<EmailAbsender> postfach, LocalDate tag) {
        Supplier<Optional<OutOfOfficeSchedule>> alle = () -> erste(notizen.findAktiveFuerAlle(tag, EINE));
        if (postfach.isEmpty()) {
            return alle.get().or(() -> erste(notizen.findAktiveOhnePostfach(tag, EINE)));
        }
        Long id = postfach.get().getId();
        return erste(notizen.findAktivePersoenliche(id, tag, EINE))
                .or(() -> erste(notizen.findAktiveFuerPostfach(id, tag, EINE)))
                .or(alle);
    }

    /** Schaltet Notizen aus, deren letzter Tag vorbei ist, und sagt, wie viele es waren. */
    @Transactional
    public int schalteAbgelaufeneAus() {
        return notizen.schalteAbgelaufeneAus(AbwesenheitAnzeige.heute(clock));
    }

    private static Optional<OutOfOfficeSchedule> erste(List<OutOfOfficeSchedule> treffer) {
        return treffer.stream().findFirst();
    }
}
