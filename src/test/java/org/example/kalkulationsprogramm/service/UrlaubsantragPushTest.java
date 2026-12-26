package org.example.kalkulationsprogramm.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.junit.jupiter.api.Test;

/** Texte aufs Handy zu einem Rückzug; Genehmigen, Ablehnen und Storno prüft der UrlaubsantragServiceTest. */
class UrlaubsantragPushTest {

    private final WebPushService webPush = mock(WebPushService.class);
    private final UrlaubsantragPush push = new UrlaubsantragPush(webPush);

    private static Urlaubsantrag antrag(Urlaubsantrag.Typ typ) {
        Mitarbeiter max = new Mitarbeiter();
        max.setId(4L);
        Urlaubsantrag a = new Urlaubsantrag();
        a.setMitarbeiter(max);
        a.setTyp(typ);
        a.setVonDatum(LocalDate.of(2026, 12, 23));
        a.setBisDatum(LocalDate.of(2027, 1, 10));
        return a;
    }

    @Test
    void rueckzugGenehmigt() {
        push.rueckzugGenehmigt(antrag(Urlaubsantrag.Typ.URLAUB));
        verify(webPush).notifyMitarbeiter(4L, "Antrag zurückgezogen", "Dein Urlaub vom 23.12.2026 bis 10.01.2027 wurde zurückgezogen.",
                "/zeiterfassung/urlaub");
    }

    @Test
    void rueckzugAbgelehnt() {
        push.rueckzugAbgelehnt(antrag(Urlaubsantrag.Typ.FORTBILDUNG));
        verify(webPush).notifyMitarbeiter(4L, "Zurückziehen abgelehnt",
                "Zurückziehen abgelehnt. Deine Fortbildung vom 23.12.2026 bis 10.01.2027 bleibt bestehen.", "/zeiterfassung/urlaub");
    }
}
