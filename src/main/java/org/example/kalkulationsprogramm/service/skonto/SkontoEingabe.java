package org.example.kalkulationsprogramm.service.skonto;

import java.math.BigDecimal;

import org.example.kalkulationsprogramm.domain.Skonto;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Prüft eingegebenes Skonto: Einstellungen, Kunde, Rechnung und PDF melden dasselbe. */
public final class SkontoEingabe {

    public static final String UNVOLLSTAENDIG = "Bitte beim Skonto Prozent und Tage eintragen.";
    public static final String PROZENT_UNGUELTIG =
            "Das Skonto muss über 0 und höchstens 20 % sein, mit höchstens zwei Nachkommastellen.";
    public static final String TAGE_UNGUELTIG = "Die Tage beim Skonto müssen zwischen 1 und 365 liegen.";

    private SkontoEingabe() {
    }

    /** @throws ResponseStatusException 400, wenn etwas fehlt oder nicht passt */
    public static Skonto geprueft(BigDecimal prozent, Integer tage) {
        if (prozent == null || tage == null) {
            throw ungueltig(UNVOLLSTAENDIG);
        }
        Skonto skonto = new Skonto(prozent, tage);
        if (!skonto.istProzentGueltig()) {
            throw ungueltig(PROZENT_UNGUELTIG);
        }
        if (!skonto.istTageGueltig()) {
            throw ungueltig(TAGE_UNGUELTIG);
        }
        return skonto;
    }

    /** Wie {@link #geprueft}, beide leer = {@link Skonto#KEINES}. */
    public static Skonto geprueftOderKeines(BigDecimal prozent, Integer tage) {
        return prozent == null && tage == null ? Skonto.KEINES : geprueft(prozent, tage);
    }

    private static ResponseStatusException ungueltig(String meldung) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, meldung);
    }
}
