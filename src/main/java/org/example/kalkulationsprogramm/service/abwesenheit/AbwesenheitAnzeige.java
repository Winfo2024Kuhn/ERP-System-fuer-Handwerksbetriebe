package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.Clock;
import java.time.LocalDate;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.Postfach.PostfachRefDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitStatus;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitZeitraumDto;
import org.example.kalkulationsprogramm.dto.abwesenheit.BetriebsAbwesenheitDto;

/** Macht aus gespeicherten Notizen die Antworten für die Oberfläche. „Heute“ ist überall der Tag in Deutschland. */
final class AbwesenheitAnzeige {

    private AbwesenheitAnzeige() {
    }

    static LocalDate heute(Clock clock) {
        return LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
    }

    static AbwesenheitDto dto(OutOfOfficeSchedule n, LocalDate heute) {
        return new AbwesenheitDto(n.getId(), n.getStartAt(), n.getEndAt(), n.isActive(), status(n, heute),
                n.getSubjectTemplate(), AbwesenheitText.bereinigt(n.getBodyTemplate()), mitSignatur(n));
    }

    static BetriebsAbwesenheitDto betrieb(OutOfOfficeSchedule n, LocalDate heute) {
        return new BetriebsAbwesenheitDto(n.getId(), n.getStartAt(), n.getEndAt(), n.isActive(), status(n, heute),
                n.getSubjectTemplate(), AbwesenheitText.bereinigt(n.getBodyTemplate()), mitSignatur(n), n.getTitle(),
                n.isAllePostfaecher(), n.getPostfaecher().stream().map(PostfachRefDto::von).toList());
    }

    static AbwesenheitZeitraumDto zeitraum(LocalDate von, LocalDate bis, LocalDate heute) {
        return new AbwesenheitZeitraumDto(von, bis, AbwesenheitStatus.von(true, von, bis, heute));
    }

    private static AbwesenheitStatus status(OutOfOfficeSchedule n, LocalDate heute) {
        return AbwesenheitStatus.von(n.isActive(), n.getStartAt(), n.getEndAt(), heute);
    }

    private static boolean mitSignatur(OutOfOfficeSchedule n) {
        return n.isSignaturAnhaengen() || n.getSignature() != null;
    }
}
