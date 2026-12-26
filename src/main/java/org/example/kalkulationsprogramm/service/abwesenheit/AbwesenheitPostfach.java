package org.example.kalkulationsprogramm.service.abwesenheit;

import org.example.kalkulationsprogramm.domain.EmailAbsender;
import org.example.kalkulationsprogramm.dto.abwesenheit.PostfachHinweis;
import org.example.kalkulationsprogramm.service.PostfachVersandService;

/** Darf über ein Postfach automatisch geantwortet werden? Die eine Regel für Anzeige, Speichern und Versand. */
public final class AbwesenheitPostfach {

    private AbwesenheitPostfach() {
    }

    /** Eingeschaltet, läuft nicht aus und ist kein reines Rechnungspostfach. */
    public static boolean antwortetAutomatisch(EmailAbsender postfach) {
        return postfach.isAktiv() && !postfach.isLaeuftAus() && PostfachVersandService.istFreiWaehlbar(postfach);
    }

    /** Warum das eigene Postfach nicht antwortet; {@code null} = es antwortet. */
    static PostfachHinweis hinweis(EmailAbsender postfach) {
        if (postfach == null) {
            return PostfachHinweis.KEIN_POSTFACH;
        }
        return antwortetAutomatisch(postfach) ? null : PostfachHinweis.ANTWORTET_NICHT;
    }
}
