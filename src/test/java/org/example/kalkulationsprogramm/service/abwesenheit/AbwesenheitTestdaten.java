package org.example.kalkulationsprogramm.service.abwesenheit;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.domain.OutOfOfficeSchedule;
import org.example.kalkulationsprogramm.dto.abwesenheit.AbwesenheitSpeichern;

/** Dummy-Daten für die Abwesenheits-Tests. */
final class AbwesenheitTestdaten {

    static final LocalDate HEUTE = LocalDate.of(2026, 12, 1);
    static final LocalDate VON = LocalDate.of(2026, 12, 23);
    static final LocalDate BIS = LocalDate.of(2027, 1, 10);

    private AbwesenheitTestdaten() {
    }

    static OutOfOfficeSchedule notiz(LocalDate von, LocalDate bis, boolean aktiv) {
        OutOfOfficeSchedule n = new OutOfOfficeSchedule();
        n.setTitle("Knie-OP");
        n.setStartAt(von);
        n.setEndAt(bis);
        n.setActive(aktiv);
        n.setSubjectTemplate("Automatische Antwort: {{subject}}");
        n.setBodyTemplate("<p>Ich bin vom {{start}} bis {{ende}} nicht da.</p>");
        return n;
    }

    static AbwesenheitSpeichern eingabe(Long id, LocalDate von, LocalDate bis, boolean aktiv) {
        return new AbwesenheitSpeichern(id, von, bis, aktiv, null, "<p>Ich bin nicht da.</p>", true);
    }

    static EmailAbsender postfach(String adresse) {
        EmailAbsender p = new EmailAbsender();
        p.setEmailAdresse(adresse);
        p.setAnzeigename("Mustermann GmbH");
        return p;
    }
}
